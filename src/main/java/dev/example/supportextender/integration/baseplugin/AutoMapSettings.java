package dev.example.supportextender.integration.baseplugin;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.configuration.file.FileConfiguration;

public record AutoMapSettings(
        boolean enabled,
        boolean runOnStartup,
        boolean restartAfterStartupAutoMap,
        boolean restartAfterCommandAutoMap,
        String restartCommand,
        boolean hardShutdownIfRestartCommandFails,
        int maxMethodCandidates,
        SemanticVersion defaultModernApiMinVersion,
        List<String> defaultModernMethodCandidates,
        List<String> defaultLegacyMethodCandidates,
        Set<String> excludedPluginNames) {
    private static final int DEFAULT_MAX_METHOD_CANDIDATES = 8;

    public static AutoMapSettings fromConfig(FileConfiguration config) {
        boolean enabled = config.getBoolean("autoMap.enabled", true);
        boolean runOnStartup = config.getBoolean("autoMap.runOnStartup", true);
        boolean restartAfterStartupAutoMap =
                config.getBoolean("autoMap.restartAfterStartupAutoMap", true);
        boolean restartAfterCommandAutoMap =
                config.getBoolean("autoMap.restartAfterCommandAutoMap", false);
        String restartCommand = normalize(config.getString("autoMap.restartCommand"), "restart");
        boolean hardShutdownIfRestartCommandFails =
                config.getBoolean("autoMap.hardShutdownIfRestartCommandFails", false);

        int maxMethodCandidates =
                Math.max(
                        1,
                        config.getInt(
                                "autoMap.maxMethodCandidates",
                                DEFAULT_MAX_METHOD_CANDIDATES));

        SemanticVersion defaultModernApiMinVersion =
                SemanticVersion.parse(
                        normalize(
                                config.getString("defaultModernApiMinVersion"),
                                BridgeSettings.DEFAULT_MODERN_CUTOFF.toString()));
        if (defaultModernApiMinVersion.isZero()) {
            defaultModernApiMinVersion = BridgeSettings.DEFAULT_MODERN_CUTOFF;
        }

        List<String> defaultModernMethodCandidates =
                BridgeSettings.sanitizeList(
                        config.getStringList("defaultModernMethodCandidates"),
                        BridgeSettings.DEFAULT_METHODS);
        List<String> defaultLegacyMethodCandidates =
                BridgeSettings.sanitizeList(
                        config.getStringList("defaultLegacyMethodCandidates"),
                        BridgeSettings.DEFAULT_METHODS);

        Set<String> excluded =
                config.getStringList("autoMap.excludePlugins").stream()
                        .map(name -> normalize(name, ""))
                        .filter(name -> !name.isBlank())
                        .map(name -> name.toLowerCase(Locale.ROOT))
                        .collect(Collectors.toCollection(LinkedHashSet::new));

        return new AutoMapSettings(
                enabled,
                runOnStartup,
                restartAfterStartupAutoMap,
                restartAfterCommandAutoMap,
                restartCommand,
                hardShutdownIfRestartCommandFails,
                maxMethodCandidates,
                defaultModernApiMinVersion,
                defaultModernMethodCandidates,
                defaultLegacyMethodCandidates,
                Set.copyOf(excluded));
    }

    private static String normalize(String value, String defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return value.trim();
    }
}
