package dev.example.supportextender.integration.baseplugin;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.bukkit.configuration.file.FileConfiguration;

public record BridgeSettings(
        String targetPluginName,
        List<String> pluginNameCandidates,
        SemanticVersion modernApiMinVersion,
        List<String> modernMethodCandidates,
        List<String> legacyMethodCandidates,
        List<VersionMethodMapping> versionMappings) {
    public static final String DEFAULT_TARGET_PLUGIN = "BasePlugin";
    public static final SemanticVersion DEFAULT_MODERN_CUTOFF = new SemanticVersion(1, 21, 10);
    public static final List<String> DEFAULT_METHODS =
            List.of("onPlayerJoin", "handleJoin", "trackJoin");

    public static BridgeSettings fromConfig(FileConfiguration config) {
        return fromRaw(
                config.getString("targetPluginName"),
                config.getStringList("targetPluginAliases"),
                config.getString("modernApiMinVersion"),
                config.getStringList("modernMethodCandidates"),
                config.getStringList("legacyMethodCandidates"),
                config.getMapList("versionMappings"),
                DEFAULT_MODERN_CUTOFF,
                DEFAULT_METHODS,
                DEFAULT_METHODS);
    }

    public static BridgeSettings fromRaw(
            String pluginNameRaw,
            List<String> pluginAliasesRaw,
            String modernApiMinVersionRaw,
            List<String> modernMethodCandidatesRaw,
            List<String> legacyMethodCandidatesRaw,
            List<?> versionMappingsRaw,
            SemanticVersion fallbackModernApiMinVersion,
            List<String> fallbackModernMethodCandidates,
            List<String> fallbackLegacyMethodCandidates) {
        String pluginName = normalize(pluginNameRaw, DEFAULT_TARGET_PLUGIN);
        List<String> aliasCandidates = sanitizeList(pluginAliasesRaw, List.of());
        List<String> pluginNameCandidates =
                Stream.concat(Stream.of(pluginName), aliasCandidates.stream())
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .distinct()
                        .toList();
        SemanticVersion modernApiMinVersion =
                SemanticVersion.parse(
                        normalize(
                                modernApiMinVersionRaw,
                                normalizeVersion(fallbackModernApiMinVersion)));
        if (modernApiMinVersion.isZero()) {
            modernApiMinVersion = fallbackModernApiMinVersion;
        }

        List<String> modernMethodCandidates =
                sanitizeList(modernMethodCandidatesRaw, fallbackModernMethodCandidates);
        List<String> legacyMethodCandidates =
                sanitizeList(legacyMethodCandidatesRaw, fallbackLegacyMethodCandidates);
        List<VersionMethodMapping> versionMappings =
                parseVersionMappings(
                        versionMappingsRaw, modernMethodCandidates, legacyMethodCandidates);

        return new BridgeSettings(
                pluginName,
                pluginNameCandidates,
                modernApiMinVersion,
                modernMethodCandidates,
                legacyMethodCandidates,
                versionMappings);
    }

    public List<String> resolveModernMethodCandidates(String pluginVersionRaw) {
        return findVersionMapping(pluginVersionRaw)
                .map(VersionMethodMapping::modernMethodCandidates)
                .orElse(modernMethodCandidates);
    }

    public List<String> resolveLegacyMethodCandidates(String pluginVersionRaw) {
        return findVersionMapping(pluginVersionRaw)
                .map(VersionMethodMapping::legacyMethodCandidates)
                .orElse(legacyMethodCandidates);
    }

    public boolean hasVersionSpecificMapping(String pluginVersionRaw) {
        return findVersionMapping(pluginVersionRaw).isPresent();
    }

    private Optional<VersionMethodMapping> findVersionMapping(String pluginVersionRaw) {
        for (VersionMethodMapping mapping : versionMappings) {
            if (mapping.matchesVersion(pluginVersionRaw)) {
                return Optional.of(mapping);
            }
        }
        return Optional.empty();
    }

    private static List<VersionMethodMapping> parseVersionMappings(
            List<?> rawMappings,
            List<String> fallbackModernMethodCandidates,
            List<String> fallbackLegacyMethodCandidates) {
        if (rawMappings == null || rawMappings.isEmpty()) {
            return List.of();
        }

        return rawMappings.stream()
                .filter(map -> map instanceof java.util.Map<?, ?>)
                .map(raw -> (java.util.Map<?, ?>) raw)
                .map(
                        mapping ->
                                VersionMethodMapping.fromRaw(
                                        readString(mapping.get("pluginVersion")),
                                        readStringList(mapping.get("modernMethodCandidates")),
                                        readStringList(mapping.get("legacyMethodCandidates")),
                                        fallbackModernMethodCandidates,
                                        fallbackLegacyMethodCandidates))
                .toList();
    }

    private static String readString(Object rawValue) {
        if (rawValue == null) {
            return null;
        }
        return String.valueOf(rawValue).trim();
    }

    private static List<String> readStringList(Object rawValue) {
        if (!(rawValue instanceof List<?> rawList)) {
            return List.of();
        }
        return rawList.stream()
                .filter(entry -> entry != null)
                .map(String::valueOf)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private static String normalizeVersion(SemanticVersion version) {
        if (version == null || version.isZero()) {
            return DEFAULT_MODERN_CUTOFF.toString();
        }
        return version.toString();
    }

    static String normalize(String value, String defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return value.trim();
    }

    static List<String> sanitizeList(List<String> values, List<String> defaults) {
        List<String> safeDefaults = defaults == null || defaults.isEmpty() ? DEFAULT_METHODS : defaults;
        List<String> safeValues = values == null ? List.of() : values;
        List<String> sanitized =
                safeValues.stream().map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
        return sanitized.isEmpty() ? safeDefaults : sanitized;
    }
}
