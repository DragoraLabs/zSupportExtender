package dev.example.supportextender.integration.baseplugin;

import org.bukkit.configuration.file.FileConfiguration;

public record RuntimeCompatibilitySettings(
        SemanticVersion minPaperVersion, SemanticVersion maxTestedPaperVersion) {
    private static final SemanticVersion DEFAULT_MIN_PAPER = new SemanticVersion(1, 19, 0);
    private static final SemanticVersion DEFAULT_MAX_TESTED_PAPER = new SemanticVersion(1, 21, 11);

    public static RuntimeCompatibilitySettings fromConfig(FileConfiguration config) {
        SemanticVersion minPaperVersion =
                SemanticVersion.parse(normalize(config.getString("minPaperVersion"), "1.19.0"));
        SemanticVersion maxTestedPaperVersion =
                SemanticVersion.parse(normalize(config.getString("maxTestedPaperVersion"), "1.21.11"));

        if (minPaperVersion.isZero()) {
            minPaperVersion = DEFAULT_MIN_PAPER;
        }
        if (maxTestedPaperVersion.isZero()) {
            maxTestedPaperVersion = DEFAULT_MAX_TESTED_PAPER;
        }

        return new RuntimeCompatibilitySettings(minPaperVersion, maxTestedPaperVersion);
    }

    private static String normalize(String value, String defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return value.trim();
    }
}
