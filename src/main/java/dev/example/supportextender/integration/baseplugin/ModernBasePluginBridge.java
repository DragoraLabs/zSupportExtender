package dev.example.supportextender.integration.baseplugin;

import java.lang.invoke.MethodHandle;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class ModernBasePluginBridge implements BasePluginBridge {
    private final Plugin basePlugin;
    private final String targetVersion;
    private final Logger logger;
    private final MethodHandle onJoinHandle;
    private volatile boolean disabled;

    public ModernBasePluginBridge(
            Plugin basePlugin,
            String targetVersion,
            Logger logger,
            List<String> methodCandidates) {
        this.basePlugin = basePlugin;
        this.targetVersion = targetVersion;
        this.logger = logger;
        this.onJoinHandle =
                MethodResolver.findVirtual(basePlugin.getClass(), methodCandidates, UUID.class, String.class);
    }

    @Override
    public String adapterName() {
        return "modern-adapter";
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
            onJoinHandle.invoke(basePlugin, player.getUniqueId(), player.getName());
        } catch (Throwable throwable) {
            disabled = true;
            logger.log(
                    Level.WARNING,
                    "Disabling modern adapter after invocation failure.",
                    throwable);
        }
    }
}
