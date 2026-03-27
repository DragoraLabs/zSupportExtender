package dev.example.supportextender.integration.advanced;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class AdvancedPluginBridgeFactory {
    private AdvancedPluginBridgeFactory() {}

    public static AdvancedPluginBridge create(JavaPlugin owner, AdvancedBridgeSettings settings) {
        PluginManager pluginManager = owner.getServer().getPluginManager();
        Plugin targetPlugin = resolveTargetPlugin(pluginManager, settings.pluginNameCandidates());
        if (targetPlugin == null) {
            return new NoopAdvancedPluginBridge("missing or disabled", "not-installed");
        }

        String targetVersion = targetPlugin.getPluginMeta().getVersion();
        Logger logger = owner.getLogger();
        List<ResolvedAdvancedHook> resolvedHooks = new ArrayList<>();
        for (AdvancedHookDefinition hookDefinition : settings.hooks()) {
            ResolvedAdvancedHook resolved =
                    AdvancedMethodResolver.resolve(targetPlugin.getClass(), hookDefinition);
            if (resolved == null && hookDefinition.signature() != AdvancedHookSignature.AUTO) {
                AdvancedHookDefinition fallbackAuto =
                        AdvancedHookDefinition.fromRaw(
                                hookDefinition.event(),
                                AdvancedHookSignature.AUTO.name(),
                                hookDefinition.methodCandidates());
                resolved = AdvancedMethodResolver.resolve(targetPlugin.getClass(), fallbackAuto);
            }
            if (resolved != null) {
                resolvedHooks.add(resolved);
            }
        }

        if (resolvedHooks.isEmpty()) {
            logger.warning(
                    "No advanced compatibility hooks found in "
                            + settings.targetPluginName()
                            + " "
                            + targetVersion
                            + ".");
            return new NoopAdvancedPluginBridge("no compatible hooks found", targetVersion);
        }

        logger.info(
                "Advanced compatibility hooks resolved for "
                        + settings.targetPluginName()
                        + " "
                        + targetVersion
                        + ": "
                        + resolvedHooks.size());
        return new ReflectiveAdvancedPluginBridge(targetPlugin, targetVersion, logger, resolvedHooks);
    }

    private static Plugin resolveTargetPlugin(PluginManager pluginManager, Iterable<String> candidates) {
        for (String candidate : candidates) {
            Plugin plugin = pluginManager.getPlugin(candidate);
            if (plugin != null && pluginManager.isPluginEnabled(plugin)) {
                return plugin;
            }
        }
        return null;
    }
}
