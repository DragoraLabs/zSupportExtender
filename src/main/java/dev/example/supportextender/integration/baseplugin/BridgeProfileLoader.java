package dev.example.supportextender.integration.baseplugin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.bukkit.configuration.file.FileConfiguration;

public final class BridgeProfileLoader {
    private BridgeProfileLoader() {}

    public static List<BridgeSettings> load(FileConfiguration config) {
        SemanticVersion fallbackModernCutoff =
                parseVersion(config.getString("defaultModernApiMinVersion"), BridgeSettings.DEFAULT_MODERN_CUTOFF);
        List<String> fallbackModernMethods =
                BridgeSettings.sanitizeList(
                        config.getStringList("defaultModernMethodCandidates"),
                        BridgeSettings.DEFAULT_METHODS);
        List<String> fallbackLegacyMethods =
                BridgeSettings.sanitizeList(
                        config.getStringList("defaultLegacyMethodCandidates"),
                        BridgeSettings.DEFAULT_METHODS);

        List<Map<?, ?>> rawProfiles = config.getMapList("pluginProfiles");
        if (rawProfiles == null || rawProfiles.isEmpty()) {
            return List.of(
                    BridgeSettings.fromRaw(
                            config.getString("targetPluginName"),
                            config.getStringList("targetPluginAliases"),
                            config.getString("modernApiMinVersion"),
                            config.getStringList("modernMethodCandidates"),
                            config.getStringList("legacyMethodCandidates"),
                            config.getMapList("versionMappings"),
                            fallbackModernCutoff,
                            fallbackModernMethods,
                            fallbackLegacyMethods));
        }

        Map<String, BridgeSettings> deduplicated = new LinkedHashMap<>();
        for (Map<?, ?> rawProfile : rawProfiles) {
            if (rawProfile == null) {
                continue;
            }

            String pluginName = asString(rawProfile.get("pluginName"));
            if (pluginName == null || pluginName.isBlank()) {
                continue;
            }

            List<String> pluginAliases = asStringList(rawProfile.get("aliases"));
            String modernApiMinVersion = asString(rawProfile.get("modernApiMinVersion"));
            List<String> modernMethodCandidates = asStringList(rawProfile.get("modernMethodCandidates"));
            List<String> legacyMethodCandidates = asStringList(rawProfile.get("legacyMethodCandidates"));
            List<Map<?, ?>> versionMappings = asMapList(rawProfile.get("versionMappings"));

            BridgeSettings settings =
                    BridgeSettings.fromRaw(
                            pluginName,
                            pluginAliases,
                            modernApiMinVersion,
                            modernMethodCandidates,
                            legacyMethodCandidates,
                            versionMappings,
                            fallbackModernCutoff,
                            fallbackModernMethods,
                            fallbackLegacyMethods);
            deduplicated.putIfAbsent(deduplicationKey(settings), settings);
        }

        if (deduplicated.isEmpty()) {
            return List.of(
                    BridgeSettings.fromRaw(
                            config.getString("targetPluginName"),
                            config.getStringList("targetPluginAliases"),
                            config.getString("modernApiMinVersion"),
                            config.getStringList("modernMethodCandidates"),
                            config.getStringList("legacyMethodCandidates"),
                            config.getMapList("versionMappings"),
                            fallbackModernCutoff,
                            fallbackModernMethods,
                            fallbackLegacyMethods));
        }
        return List.copyOf(deduplicated.values());
    }

    public static String normalizedPluginKey(String pluginName) {
        if (pluginName == null) {
            return "";
        }
        return pluginName.toLowerCase(Locale.ROOT);
    }

    private static String asString(Object raw) {
        if (raw == null) {
            return null;
        }
        return String.valueOf(raw).trim();
    }

    private static List<String> asStringList(Object raw) {
        if (!(raw instanceof List<?> rawList)) {
            return List.of();
        }

        List<String> values = new ArrayList<>(rawList.size());
        for (Object value : rawList) {
            if (value == null) {
                continue;
            }
            String text = String.valueOf(value).trim();
            if (!text.isEmpty()) {
                values.add(text);
            }
        }
        return values;
    }

    private static List<Map<?, ?>> asMapList(Object raw) {
        if (!(raw instanceof List<?> rawList)) {
            return List.of();
        }
        List<Map<?, ?>> values = new ArrayList<>(rawList.size());
        for (Object item : rawList) {
            if (item instanceof Map<?, ?> map) {
                values.add(map);
            }
        }
        return values;
    }

    private static SemanticVersion parseVersion(String rawValue, SemanticVersion fallback) {
        SemanticVersion parsed = SemanticVersion.parse(rawValue);
        return parsed.isZero() ? fallback : parsed;
    }

    private static String deduplicationKey(BridgeSettings settings) {
        return settings.pluginNameCandidates().stream()
                .map(BridgeProfileLoader::normalizedPluginKey)
                .sorted(Comparator.naturalOrder())
                .collect(Collectors.joining("|"));
    }
}
