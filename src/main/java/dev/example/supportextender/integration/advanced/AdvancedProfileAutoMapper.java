package dev.example.supportextender.integration.advanced;

import dev.example.supportextender.SupportExtenderPlugin;
import dev.example.supportextender.integration.baseplugin.AutoMapSettings;
import dev.example.supportextender.integration.baseplugin.BridgeProfileLoader;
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
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class AdvancedProfileAutoMapper {
    private final SupportExtenderPlugin owner;

    public AdvancedProfileAutoMapper(SupportExtenderPlugin owner) {
        this.owner = owner;
    }

    public AdvancedAutoMapResult generateAndPersistMissingProfiles(AutoMapSettings settings) {
        List<Map<?, ?>> existingRawProfiles = owner.getConfig().getMapList("advancedPluginProfiles");
        List<Map<String, Object>> writableProfiles = new ArrayList<>(existingRawProfiles.size());
        for (Map<?, ?> raw : existingRawProfiles) {
            writableProfiles.add(copyProfile(raw));
        }

        Map<String, Integer> profileIndexByPluginKey = indexProfilesByCandidates(writableProfiles);
        Set<String> excludedKeys = new LinkedHashSet<>(settings.excludedPluginNames());
        excludedKeys.add(BridgeProfileLoader.normalizedPluginKey(owner.getPluginMeta().getName()));

        int addedProfileCount = 0;
        int updatedProfileCount = 0;
        int addedHookCount = 0;
        Set<String> changedPluginNames = new LinkedHashSet<>();

        Plugin[] installedPlugins = owner.getServer().getPluginManager().getPlugins();
        for (Plugin plugin : installedPlugins) {
            if (plugin == null) {
                continue;
            }

            String pluginName = plugin.getName();
            String pluginKey = BridgeProfileLoader.normalizedPluginKey(pluginName);
            if (pluginKey.isBlank() || excludedKeys.contains(pluginKey)) {
                continue;
            }

            List<String> aliases = extractAliases(plugin, pluginName);
            List<HookCandidate> hookCandidates =
                    discoverHookCandidates(plugin.getClass(), settings.maxMethodCandidates());
            if (hookCandidates.isEmpty()) {
                hookCandidates =
                        List.of(
                                new HookCandidate(
                                        AdvancedHookEvent.PLAYER_JOIN,
                                        AdvancedHookSignature.PLAYER,
                                        List.of("onPlayerJoin", "handleJoin", "trackJoin")));
            }

            int profileIndex = resolveProfileIndex(profileIndexByPluginKey, pluginName, aliases);
            boolean newlyCreatedProfile = profileIndex < 0;
            if (newlyCreatedProfile) {
                writableProfiles.add(newProfile(pluginName, aliases));
                profileIndex = writableProfiles.size() - 1;
                addedProfileCount++;
            }

            Map<String, Object> profile = writableProfiles.get(profileIndex);
            boolean changed = false;
            if (mergeAliases(profile, aliases, pluginName)) {
                changed = true;
            }

            for (HookCandidate hookCandidate : hookCandidates) {
                HookUpsertResult upsertResult =
                        upsertHook(profile, hookCandidate, settings.maxMethodCandidates());
                changed |= upsertResult.changed();
                addedHookCount += upsertResult.addedHook() ? 1 : 0;
            }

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
            owner.getConfig().set("advancedPluginProfiles", writableProfiles);
            owner.saveConfig();
        }

        return new AdvancedAutoMapResult(
                installedPlugins.length,
                addedProfileCount,
                updatedProfileCount,
                addedHookCount,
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

    private static Map<String, Object> newProfile(String pluginName, List<String> aliases) {
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("pluginName", pluginName);
        profile.put("aliases", new ArrayList<>(aliases));
        profile.put("hooks", new ArrayList<Map<String, Object>>());
        profile.put("generatedBy", "zSupportExtenderAutoMap");
        profile.put("generatedAtEpochSecond", Instant.now().getEpochSecond());
        return profile;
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

    private static HookUpsertResult upsertHook(
            Map<String, Object> profile, HookCandidate hookCandidate, int maxMethodCandidates) {
        List<Map<String, Object>> hooks = readHooks(profile.get("hooks"));
        for (Map<String, Object> hook : hooks) {
            AdvancedHookEvent event = AdvancedHookEvent.fromRaw(readString(hook.get("event")));
            AdvancedHookSignature signature =
                    AdvancedHookSignature.fromRaw(readString(hook.get("signature")));
            if (event != hookCandidate.event() || signature != hookCandidate.signature()) {
                continue;
            }

            boolean changed = false;
            List<String> mergedMethods =
                    mergeMethodCandidates(
                            readStringList(hook.get("methodCandidates")),
                            hookCandidate.methodCandidates(),
                            maxMethodCandidates);
            if (!mergedMethods.equals(readStringList(hook.get("methodCandidates")))) {
                hook.put("methodCandidates", mergedMethods);
                changed = true;
            }
            if (!hookCandidate.event().name().equals(readString(hook.get("event")))) {
                hook.put("event", hookCandidate.event().name());
                changed = true;
            }
            if (!hookCandidate.signature().name().equals(readString(hook.get("signature")))) {
                hook.put("signature", hookCandidate.signature().name());
                changed = true;
            }
            if (changed) {
                hook.put("generatedBy", "zSupportExtenderAutoMap");
                hook.put("generatedAtEpochSecond", Instant.now().getEpochSecond());
                profile.put("hooks", hooks);
            }
            return new HookUpsertResult(changed, false);
        }

        Map<String, Object> hook = new LinkedHashMap<>();
        hook.put("event", hookCandidate.event().name());
        hook.put("signature", hookCandidate.signature().name());
        hook.put("methodCandidates", new ArrayList<>(hookCandidate.methodCandidates()));
        hook.put("generatedBy", "zSupportExtenderAutoMap");
        hook.put("generatedAtEpochSecond", Instant.now().getEpochSecond());
        hooks.add(hook);
        profile.put("hooks", hooks);
        return new HookUpsertResult(true, true);
    }

    private static List<Map<String, Object>> readHooks(Object rawValue) {
        if (!(rawValue instanceof List<?> rawList)) {
            return new ArrayList<>();
        }

        List<Map<String, Object>> hooks = new ArrayList<>(rawList.size());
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
            hooks.add(copied);
        }
        return hooks;
    }

    private static List<HookCandidate> discoverHookCandidates(
            Class<?> pluginClass, int maxMethodCandidates) {
        Map<HookKey, Map<String, Integer>> scores = new LinkedHashMap<>();
        for (Method method : pluginClass.getMethods()) {
            if (method.isSynthetic() || Modifier.isStatic(method.getModifiers())) {
                continue;
            }

            List<AdvancedHookSignature> signatures = recognizedSignatures(method);
            if (signatures.isEmpty()) {
                continue;
            }

            String methodNameLower = method.getName().toLowerCase(Locale.ROOT);
            List<AdvancedHookEvent> events = detectedEvents(methodNameLower);
            if (events.isEmpty()) {
                continue;
            }

            for (AdvancedHookEvent event : events) {
                for (AdvancedHookSignature signature : signatures) {
                    HookKey key = new HookKey(event, signature);
                    scores.computeIfAbsent(key, ignored -> new LinkedHashMap<>())
                            .merge(method.getName(), scoreMethod(event, signature, method), Math::max);
                }
            }
        }

        List<HookCandidate> hooks = new ArrayList<>();
        for (AdvancedHookEvent event : AdvancedHookEvent.values()) {
            for (AdvancedHookSignature signature : preferredSignatures(event)) {
                Map<String, Integer> methodScores = scores.get(new HookKey(event, signature));
                if (methodScores == null || methodScores.isEmpty()) {
                    continue;
                }
                List<String> methodCandidates =
                        methodScores.entrySet().stream()
                                .sorted(
                                        Comparator
                                                .<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue)
                                                .reversed()
                                                .thenComparing(Map.Entry::getKey))
                                .map(Map.Entry::getKey)
                                .limit(Math.max(1, maxMethodCandidates))
                                .toList();
                hooks.add(new HookCandidate(event, signature, methodCandidates));
                break;
            }
        }
        return hooks;
    }

    private static List<AdvancedHookSignature> recognizedSignatures(Method method) {
        Class<?>[] parameters = method.getParameterTypes();
        List<AdvancedHookSignature> signatures = new ArrayList<>(3);
        if (parameters.length == 1 && Player.class.isAssignableFrom(parameters[0])) {
            signatures.add(AdvancedHookSignature.PLAYER);
        }
        if (parameters.length == 2
                && UUID.class.isAssignableFrom(parameters[0])
                && String.class.equals(parameters[1])) {
            signatures.add(AdvancedHookSignature.UUID_NAME);
        }
        if (parameters.length == 2
                && Player.class.isAssignableFrom(parameters[0])
                && String.class.equals(parameters[1])) {
            signatures.add(AdvancedHookSignature.PLAYER_AND_MESSAGE);
        }
        if (parameters.length == 1 && String.class.equals(parameters[0])) {
            signatures.add(AdvancedHookSignature.MESSAGE_ONLY);
        }
        if (parameters.length == 0) {
            signatures.add(AdvancedHookSignature.NONE);
        }

        if (supportsAutoSignature(parameters)) {
            signatures.add(AdvancedHookSignature.AUTO);
        }
        return signatures.stream().distinct().toList();
    }

    private static List<AdvancedHookEvent> detectedEvents(String methodNameLower) {
        List<AdvancedHookEvent> events = new ArrayList<>(3);
        if (methodNameLower.contains("join")
                || methodNameLower.contains("login")
                || methodNameLower.contains("connect")) {
            events.add(AdvancedHookEvent.PLAYER_JOIN);
        }
        if (methodNameLower.contains("quit")
                || methodNameLower.contains("leave")
                || methodNameLower.contains("disconnect")) {
            events.add(AdvancedHookEvent.PLAYER_QUIT);
        }
        if (methodNameLower.contains("command")
                || methodNameLower.contains("cmd")
                || methodNameLower.contains("process")) {
            events.add(AdvancedHookEvent.PLAYER_COMMAND);
        }
        return events;
    }

    private static int scoreMethod(
            AdvancedHookEvent event, AdvancedHookSignature signature, Method method) {
        String methodName = method.getName().toLowerCase(Locale.ROOT);
        int score = 0;

        score += switch (event) {
            case PLAYER_JOIN ->
                    containsAny(methodName, "join", "login", "connect") ? 80 : 0;
            case PLAYER_QUIT ->
                    containsAny(methodName, "quit", "leave", "disconnect") ? 80 : 0;
            case PLAYER_COMMAND ->
                    containsAny(methodName, "command", "cmd", "process") ? 80 : 0;
        };

        if (methodName.startsWith("on")) {
            score += 15;
        }
        if (Void.TYPE.equals(method.getReturnType())) {
            score += 10;
        }
        score += signaturePriority(event, signature);
        return score;
    }

    private static int signaturePriority(
            AdvancedHookEvent event, AdvancedHookSignature signature) {
        return switch (event) {
            case PLAYER_JOIN, PLAYER_QUIT -> switch (signature) {
                case PLAYER -> 30;
                case UUID_NAME -> 20;
                case NONE -> 10;
                case AUTO -> 6;
                case PLAYER_AND_MESSAGE, MESSAGE_ONLY -> 0;
            };
            case PLAYER_COMMAND -> switch (signature) {
                case PLAYER_AND_MESSAGE -> 30;
                case MESSAGE_ONLY -> 25;
                case PLAYER -> 20;
                case NONE -> 10;
                case AUTO -> 8;
                case UUID_NAME -> 0;
            };
        };
    }

    private static List<AdvancedHookSignature> preferredSignatures(AdvancedHookEvent event) {
        return switch (event) {
            case PLAYER_JOIN, PLAYER_QUIT ->
                    List.of(
                            AdvancedHookSignature.PLAYER,
                            AdvancedHookSignature.UUID_NAME,
                            AdvancedHookSignature.NONE,
                            AdvancedHookSignature.AUTO);
            case PLAYER_COMMAND ->
                    List.of(
                            AdvancedHookSignature.PLAYER_AND_MESSAGE,
                            AdvancedHookSignature.MESSAGE_ONLY,
                            AdvancedHookSignature.PLAYER,
                            AdvancedHookSignature.NONE,
                            AdvancedHookSignature.AUTO);
        };
    }

    private static boolean supportsAutoSignature(Class<?>[] parameters) {
        if (parameters.length > 5) {
            return false;
        }
        for (Class<?> parameter : parameters) {
            if (Player.class.isAssignableFrom(parameter)
                    || CommandSender.class.isAssignableFrom(parameter)
                    || OfflinePlayer.class.isAssignableFrom(parameter)
                    || UUID.class.isAssignableFrom(parameter)
                    || String.class.equals(parameter)
                    || boolean.class.equals(parameter)
                    || Boolean.class.equals(parameter)
                    || int.class.equals(parameter)
                    || Integer.class.equals(parameter)
                    || long.class.equals(parameter)
                    || Long.class.equals(parameter)
                    || parameter.isEnum()) {
                continue;
            }
            return false;
        }
        return true;
    }

    private static boolean containsAny(String value, String... tokens) {
        for (String token : tokens) {
            if (value.contains(token)) {
                return true;
            }
        }
        return false;
    }

    private static List<String> mergeMethodCandidates(
            List<String> existing, List<String> discovered, int maxMethodCandidates) {
        LinkedHashSet<String> merged = new LinkedHashSet<>(existing);
        merged.addAll(discovered);
        return merged.stream().limit(Math.max(1, maxMethodCandidates)).toList();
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
            if (entry.getKey() != null) {
                copied.put(String.valueOf(entry.getKey()), entry.getValue());
            }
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

    private record HookKey(AdvancedHookEvent event, AdvancedHookSignature signature) {}

    private record HookCandidate(
            AdvancedHookEvent event, AdvancedHookSignature signature, List<String> methodCandidates) {}

    private record HookUpsertResult(boolean changed, boolean addedHook) {}
}
