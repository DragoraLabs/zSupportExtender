package dev.example.supportextender.integration.baseplugin;

import java.lang.invoke.MethodHandle;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class LegacyBasePluginBridge implements BasePluginBridge {
    private final Plugin basePlugin;
    private final String targetVersion;
    private final Logger logger;
    private final MethodHandle onJoinHandle;
    private volatile boolean disabled;

    public LegacyBasePluginBridge(
            Plugin basePlugin,
            String targetVersion,
            Logger logger,
            List<String> methodCandidates) {
        this.basePlugin = basePlugin;
        this.targetVersion = targetVersion;
        this.logger = logger;
        this.onJoinHandle = MethodResolver.findVirtual(basePlugin.getClass(), methodCandidates, Player.class);
    }

    @Override
    public String adapterName() {
        return "legacy-adapter";
    }

    @Override
    public String targetVersion() {
        return targetVersion;
    }

    @Override
    public boolean isAvailable() {
        return onJoinHandle != null && !disabled;
    }

    @Override
    public void onPlayerJoin(Player player) {
        if (!isAvailable()) {
            return;
        }

        try {
            onJoinHandle.invoke(basePlugin, player);
        } catch (Throwable throwable) {
            disabled = true;
            logger.log(
                    Level.WARNING,
                    "Disabling legacy adapter after invocation failure.",
                    throwable);
        }
    }
}
