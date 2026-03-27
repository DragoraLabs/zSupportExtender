package dev.example.supportextender.integration.baseplugin;

import dev.example.supportextender.SupportExtenderPlugin;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class PluginProfileAutoMapper {
    private final SupportExtenderPlugin owner;

    public PluginProfileAutoMapper(SupportExtenderPlugin owner) {
        this.owner = owner;
    }

    public AutoMapResult generateAndPersistMissingProfiles(
            List<BridgeSettings> existingProfiles, AutoMapSettings settings) {
        List<Map<?, ?>> existingRawProfiles = owner.getConfig().getMapList("pluginProfiles");
        List<Map<String, Object>> writableProfiles = new ArrayList<>(existingRawProfiles.size());
        for (Map<?, ?> raw : existingRawProfiles) {
            writableProfiles.add(copyProfile(raw));
        }

        Map<String, Integer> profileIndexByPluginKey = indexProfilesByCandidates(writableProfiles);
        Set<String> excludedPluginKeys = new LinkedHashSet<>(settings.excludedPluginNames());
        excludedPluginKeys.add(
                BridgeProfileLoader.normalizedPluginKey(owner.getPluginMeta().getName()));

        // Keep already parsed profiles represented in the index, even if config is being migrated.
        for (BridgeSettings profile : existingProfiles) {
            for (String candidate : profile.pluginNameCandidates()) {
                profileIndexByPluginKey.putIfAbsent(
                        BridgeProfileLoader.normalizedPluginKey(candidate), -1);
            }
        }

        int addedProfileCount = 0;
        int updatedProfileCount = 0;
        int addedVersionMappingCount = 0;
        Set<String> changedPluginNames = new LinkedHashSet<>();

        Plugin[] installedPlugins = owner.getServer().getPluginManager().getPlugins();
        for (Plugin plugin : installedPlugins) {
            if (plugin == null) {
                continue;
            }

            String pluginName = plugin.getName();
            String pluginKey = BridgeProfileLoader.normalizedPluginKey(pluginName);
            if (pluginKey.isBlank() || excludedPluginKeys.contains(pluginKey)) {
                continue;
            }

            List<String> aliases = extractAliases(plugin, pluginName);
            List<String> methodCandidatesFromModern =
                    discoverModernCandidates(plugin.getClass(), settings.maxMethodCandidates());
            List<String> methodCandidatesFromLegacy =
                    discoverLegacyCandidates(plugin.getClass(), settings.maxMethodCandidates());

            List<String> modernMethodCandidates =
                    methodCandidatesFromModern.isEmpty()
                            ? settings.defaultModernMethodCandidates()
                            : methodCandidatesFromModern;
            List<String> legacyMethodCandidates =
                    methodCandidatesFromLegacy.isEmpty()
                            ? settings.defaultLegacyMethodCandidates()
                            : methodCandidatesFromLegacy;

            int profileIndex =
                    resolveProfileIndex(profileIndexByPluginKey, pluginName, aliases);
            boolean newlyCreatedProfile = profileIndex < 0;
            if (newlyCreatedProfile) {
                Map<String, Object> generatedProfile =
                        newProfile(pluginName, aliases, settings);
                writableProfiles.add(generatedProfile);
                profileIndex = writableProfiles.size() - 1;
                addedProfileCount++;
            }

            Map<String, Object> profile = writableProfiles.get(profileIndex);
            boolean changed = false;
            if (mergeAliases(profile, aliases, pluginName)) {
                changed = true;
            }

            VersionMappingUpsertResult mappingResult =
                    upsertVersionMapping(
                            profile,
                            plugin.getPluginMeta().getVersion(),
                            modernMethodCandidates,
                            legacyMethodCandidates,
                            settings.maxMethodCandidates());
            changed |= mappingResult.changed();
            addedVersionMappingCount += mappingResult.addedMapping() ? 1 : 0;

            if (newlyCreatedProfile || changed) {
                changedPluginNames.add(pluginName);
            }
            if (!newlyCreatedProfile && changed) {
                updatedProfileCount++;
            }

            registerProfileCandidates(profileIndexByPluginKey, profileIndex, profile);
            for (String alias : aliases) {
                profileIndexByPluginKey.putIfAbsent(
                        BridgeProfileLoader.normalizedPluginKey(alias), profileIndex);
            }
            profileIndexByPluginKey.putIfAbsent(pluginKey, profileIndex);
        }

        boolean changedConfig = addedProfileCount > 0 || updatedProfileCount > 0;
        if (changedConfig) {
            owner.getConfig().set("pluginProfiles", writableProfiles);
            owner.saveConfig();
        }

        return new AutoMapResult(
                installedPlugins.length,
                addedProfileCount,
                updatedProfileCount,
                addedVersionMappingCount,
                List.copyOf(changedPluginNames),
                changedConfig);
    }

    private static int resolveProfileIndex(
            Map<String, Integer> profileIndexByPluginKey,
            String pluginName,
            List<String> aliases) {
        Integer index =
                profileIndexByPluginKey.get(BridgeProfileLoader.normalizedPluginKey(pluginName));
        if (index != null && index >= 0) {
            return index;
        }
        for (String alias : aliases) {
            Integer aliasIndex =
                    profileIndexByPluginKey.get(BridgeProfileLoader.normalizedPluginKey(alias));
            if (aliasIndex != null && aliasIndex >= 0) {
                return aliasIndex;
            }
        }
        return -1;
    }

    private static Map<String, Integer> indexProfilesByCandidates(List<Map<String, Object>> profiles) {
        Map<String, Integer> index = new LinkedHashMap<>();
        for (int i = 0; i < profiles.size(); i++) {
            registerProfileCandidates(index, i, profiles.get(i));
        }
        return index;
    }

    private static void registerProfileCandidates(
            Map<String, Integer> index, int profileIndex, Map<String, Object> profile) {
        String pluginName = readString(profile.get("pluginName"));
        if (pluginName != null && !pluginName.isBlank()) {
            index.putIfAbsent(BridgeProfileLoader.normalizedPluginKey(pluginName), profileIndex);
        }

        for (String alias : readStringList(profile.get("aliases"))) {
            index.putIfAbsent(BridgeProfileLoader.normalizedPluginKey(alias), profileIndex);
        }
    }

    private static Map<String, Object> newProfile(
            String pluginName, List<String> aliases, AutoMapSettings settings) {
        Map<String, Object> generatedProfile = new LinkedHashMap<>();
        generatedProfile.put("pluginName", pluginName);
        generatedProfile.put("aliases", new ArrayList<>(aliases));
        generatedProfile.put("modernApiMinVersion", settings.defaultModernApiMinVersion().toString());
        generatedProfile.put("modernMethodCandidates", settings.defaultModernMethodCandidates());
        generatedProfile.put("legacyMethodCandidates", settings.defaultLegacyMethodCandidates());
        generatedProfile.put("versionMappings", new ArrayList<Map<String, Object>>());
        generatedProfile.put("generatedBy", "zSupportExtenderAutoMap");
        generatedProfile.put("generatedAtEpochSecond", Instant.now().getEpochSecond());
        return generatedProfile;
    }

    private static boolean mergeAliases(
            Map<String, Object> profile, List<String> discoveredAliases, String pluginName) {
        List<String> existingAliases = readStringList(profile.get("aliases"));
        LinkedHashSet<String> merged = new LinkedHashSet<>(existingAliases);
        for (String alias : discoveredAliases) {
            if (!alias.equalsIgnoreCase(pluginName)) {
                merged.add(alias);
            }
        }

        if (merged.size() == existingAliases.size() && merged.containsAll(existingAliases)) {
            return false;
        }
        profile.put("aliases", new ArrayList<>(merged));
        return true;
    }

    private static VersionMappingUpsertResult upsertVersionMapping(
            Map<String, Object> profile,
            String pluginVersionRaw,
            List<String> discoveredModernCandidates,
            List<String> discoveredLegacyCandidates,
            int maxMethodCandidates) {
        List<Map<String, Object>> mappings = readVersionMappings(profile.get("versionMappings"));
        String versionKey = VersionMethodMapping.normalizeVersionKey(pluginVersionRaw);

        for (Map<String, Object> mapping : mappings) {
            String existingKey =
                    VersionMethodMapping.normalizeVersionKey(readString(mapping.get("pluginVersion")));
            if (!existingKey.equals(versionKey)) {
                continue;
            }

            boolean changed = false;
            List<String> mergedModern =
                    mergeMethodCandidates(
                            readStringList(mapping.get("modernMethodCandidates")),
                            discoveredModernCandidates,
                            maxMethodCandidates);
            List<String> mergedLegacy =
                    mergeMethodCandidates(
                            readStringList(mapping.get("legacyMethodCandidates")),
                            discoveredLegacyCandidates,
                            maxMethodCandidates);

            if (!mergedModern.equals(readStringList(mapping.get("modernMethodCandidates")))) {
                mapping.put("modernMethodCandidates", mergedModern);
                changed = true;
            }
            if (!mergedLegacy.equals(readStringList(mapping.get("legacyMethodCandidates")))) {
                mapping.put("legacyMethodCandidates", mergedLegacy);
                changed = true;
            }
            String existingStoredVersion = readString(mapping.get("pluginVersion"));
            if (existingStoredVersion == null || !existingStoredVersion.equals(versionKey)) {
                mapping.put("pluginVersion", versionKey);
                changed = true;
            }

            if (changed) {
                mapping.put("generatedBy", "zSupportExtenderAutoMap");
                mapping.put("generatedAtEpochSecond", Instant.now().getEpochSecond());
                profile.put("versionMappings", mappings);
            }
            return new VersionMappingUpsertResult(changed, false);
        }

        Map<String, Object> newMapping = new LinkedHashMap<>();
        newMapping.put("pluginVersion", versionKey);
        newMapping.put("modernMethodCandidates", new ArrayList<>(discoveredModernCandidates));
        newMapping.put("legacyMethodCandidates", new ArrayList<>(discoveredLegacyCandidates));
        newMapping.put("generatedBy", "zSupportExtenderAutoMap");
        newMapping.put("generatedAtEpochSecond", Instant.now().getEpochSecond());
        mappings.add(newMapping);
        profile.put("versionMappings", mappings);
        return new VersionMappingUpsertResult(true, true);
    }

    private static List<String> mergeMethodCandidates(
            List<String> existing, List<String> discovered, int maxMethodCandidates) {
        LinkedHashSet<String> merged = new LinkedHashSet<>(existing);
        merged.addAll(discovered);
        return merged.stream().limit(Math.max(1, maxMethodCandidates)).toList();
    }

    private static List<Map<String, Object>> readVersionMappings(Object rawValue) {
        if (!(rawValue instanceof List<?> rawList)) {
            return new ArrayList<>();
        }

        List<Map<String, Object>> mappings = new ArrayList<>(rawList.size());
        for (Object item : rawList) {
            if (!(item instanceof Map<?, ?> rawMap)) {
                continue;
            }
            Map<String, Object> copied = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                if (entry.getKey() != null) {
                    copied.put(String.valueOf(entry.getKey()), entry.getValue());
                }
            }
            mappings.add(copied);
        }
        return mappings;
    }

    private static List<String> discoverLegacyCandidates(Class<?> pluginClass, int maxCandidates) {
        Map<String, Integer> scores = new LinkedHashMap<>();
        for (Method method : pluginClass.getMethods()) {
            if (isLegacySignature(method)) {
                int score = scoreMethodName(method);
                scores.merge(method.getName(), score, Math::max);
            }
        }
        return pickTopCandidates(scores, maxCandidates);
    }

    private static List<String> discoverModernCandidates(Class<?> pluginClass, int maxCandidates) {
        Map<String, Integer> scores = new LinkedHashMap<>();
        for (Method method : pluginClass.getMethods()) {
            if (isModernSignature(method)) {
                int score = scoreMethodName(method);
                scores.merge(method.getName(), score, Math::max);
            }
        }
        return pickTopCandidates(scores, maxCandidates);
    }

    private static boolean isLegacySignature(Method method) {
        if (method.isSynthetic() || Modifier.isStatic(method.getModifiers())) {
            return false;
        }
        Class<?>[] parameters = method.getParameterTypes();
        return parameters.length == 1 && Player.class.isAssignableFrom(parameters[0]);
    }

    private static boolean isModernSignature(Method method) {
        if (method.isSynthetic() || Modifier.isStatic(method.getModifiers())) {
            return false;
        }
        Class<?>[] parameters = method.getParameterTypes();
        return parameters.length == 2
                && UUID.class.isAssignableFrom(parameters[0])
                && String.class.equals(parameters[1]);
    }

    private static List<String> pickTopCandidates(Map<String, Integer> scores, int maxCandidates) {
        return scores.entrySet().stream()
                .sorted(
                        Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue)
                                .reversed()
                                .thenComparing(Map.Entry::getKey))
                .map(Map.Entry::getKey)
                .limit(Math.max(1, maxCandidates))
                .toList();
    }

    private static int scoreMethodName(Method method) {
        String methodName = method.getName().toLowerCase(Locale.ROOT);
        int score = 0;

        if (methodName.contains("join")) {
            score += 80;
        }
        if (methodName.contains("login")) {
            score += 60;
        }
        if (methodName.contains("connect")) {
            score += 45;
        }
        if (methodName.contains("player")) {
            score += 30;
        }
        if (methodName.contains("track")) {
            score += 20;
        }
        if (methodName.contains("handle")) {
            score += 20;
        }
        if (methodName.startsWith("on")) {
            score += 10;
        }
        if (Void.TYPE.equals(method.getReturnType())) {
            score += 10;
        }
        return score;
    }

    private static List<String> extractAliases(Plugin plugin, String pluginName) {
        Set<String> aliases = new LinkedHashSet<>();
        for (String alias : plugin.getPluginMeta().getProvidedPlugins()) {
            if (alias == null) {
                continue;
            }
            String cleaned = alias.trim();
            if (!cleaned.isEmpty() && !cleaned.equalsIgnoreCase(pluginName)) {
                aliases.add(cleaned);
            }
        }
        return List.copyOf(aliases);
    }

    private static Map<String, Object> copyProfile(Map<?, ?> rawProfile) {
        Map<String, Object> copied = new LinkedHashMap<>();
        if (rawProfile == null || rawProfile.isEmpty()) {
            return copied;
        }

        for (Map.Entry<?, ?> entry : rawProfile.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            copied.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return copied;
    }

    private static String readString(Object rawValue) {
        if (rawValue == null) {
            return "";
        }
        return String.valueOf(rawValue).trim();
    }

    private static List<String> readStringList(Object rawValue) {
        if (!(rawValue instanceof List<?> rawList)) {
            return List.of();
        }
        return rawList.stream()
                .filter(item -> item != null)
                .map(String::valueOf)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
    }

    private record VersionMappingUpsertResult(boolean changed, boolean addedMapping) {}
}
