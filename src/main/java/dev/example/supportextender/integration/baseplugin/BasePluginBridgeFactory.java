package dev.example.supportextender.integration.baseplugin;

import java.util.List;
import java.util.logging.Logger;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class BasePluginBridgeFactory {
    private BasePluginBridgeFactory() {}

    public static BasePluginBridge create(JavaPlugin owner, BridgeSettings settings) {
        PluginManager pluginManager = owner.getServer().getPluginManager();
        Plugin basePlugin = resolveTargetPlugin(pluginManager, settings.pluginNameCandidates());
        if (basePlugin == null) {
            return new NoopBasePluginBridge("missing or disabled", "not-installed");
        }

        String targetVersion = basePlugin.getPluginMeta().getVersion();
        SemanticVersion version = SemanticVersion.parse(targetVersion);
        Logger logger = owner.getLogger();
        List<String> modernMethodCandidates =
                settings.resolveModernMethodCandidates(targetVersion);
        List<String> legacyMethodCandidates =
                settings.resolveLegacyMethodCandidates(targetVersion);

        if (settings.hasVersionSpecificMapping(targetVersion)) {
            logger.info(
                    "Using version-specific mapping for "
                            + settings.targetPluginName()
                            + " "
                            + targetVersion
                            + ".");
        }

        boolean preferModern = version.isAtLeast(settings.modernApiMinVersion());
        BasePluginBridge preferred =
                preferModern
                        ? new ModernBasePluginBridge(
                                basePlugin, targetVersion, logger, modernMethodCandidates)
                        : new LegacyBasePluginBridge(
                                basePlugin, targetVersion, logger, legacyMethodCandidates);
        if (preferred.isAvailable()) {
            return preferred;
        }

        BasePluginBridge fallback =
                preferModern
                        ? new LegacyBasePluginBridge(
                                basePlugin, targetVersion, logger, legacyMethodCandidates)
                        : new ModernBasePluginBridge(
                                basePlugin, targetVersion, logger, modernMethodCandidates);
        if (fallback.isAvailable()) {
            logger.warning(
                    "Preferred adapter unavailable for "
                            + settings.targetPluginName()
                            + " "
                            + targetVersion
                            + ". Using fallback: "
                            + fallback.adapterName());
            return fallback;
        }

        logger.warning(
                "No compatible hooks found in "
                        + settings.targetPluginName()
                        + " "
                        + targetVersion
                        + ". Integration disabled.");
        return new NoopBasePluginBridge("no compatible methods found", targetVersion);
    }

    private static Plugin resolveTargetPlugin(PluginManager pluginManager, Iterable<String> nameCandidates) {
        for (String candidate : nameCandidates) {
            Plugin plugin = pluginManager.getPlugin(candidate);
            if (plugin != null && pluginManager.isPluginEnabled(plugin)) {
                return plugin;
            }
        }
        return null;
    }
}
