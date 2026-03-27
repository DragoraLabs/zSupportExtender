package dev.example.supportextender.integration.baseplugin;

import java.util.List;
import java.util.Locale;

public record VersionMethodMapping(
        String pluginVersion,
        List<String> modernMethodCandidates,
        List<String> legacyMethodCandidates) {
    public static final String UNKNOWN_VERSION_KEY = "unknown";

    public static VersionMethodMapping fromRaw(
            String pluginVersionRaw,
            List<String> modernMethodCandidatesRaw,
            List<String> legacyMethodCandidatesRaw,
            List<String> fallbackModernMethodCandidates,
            List<String> fallbackLegacyMethodCandidates) {
        String versionKey = normalizeVersionKey(pluginVersionRaw);
        List<String> modernMethodCandidates =
                BridgeSettings.sanitizeList(
                        modernMethodCandidatesRaw, fallbackModernMethodCandidates);
        List<String> legacyMethodCandidates =
                BridgeSettings.sanitizeList(
                        legacyMethodCandidatesRaw, fallbackLegacyMethodCandidates);
        return new VersionMethodMapping(versionKey, modernMethodCandidates, legacyMethodCandidates);
    }

    public boolean matchesVersion(String pluginVersionRaw) {
        return pluginVersion.equals(normalizeVersionKey(pluginVersionRaw));
    }

    public static String normalizeVersionKey(String rawVersion) {
        SemanticVersion parsed = SemanticVersion.parse(rawVersion);
        if (!parsed.isZero()) {
            return parsed.toString();
        }
        if (rawVersion == null || rawVersion.isBlank()) {
            return UNKNOWN_VERSION_KEY;
        }
        return rawVersion.trim().toLowerCase(Locale.ROOT);
    }
}
