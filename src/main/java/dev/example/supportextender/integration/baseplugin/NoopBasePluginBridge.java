package dev.example.supportextender.integration.baseplugin;

import org.bukkit.entity.Player;

public final class NoopBasePluginBridge implements BasePluginBridge {
    private final String reason;
    private final String targetVersion;

    public NoopBasePluginBridge(String reason, String targetVersion) {
        this.reason = reason;
        this.targetVersion = targetVersion;
    }

    @Override
    public String adapterName() {
        return "none";
    }

    @Override
    public String targetVersion() {
        return targetVersion + " (" + reason + ")";
    }

    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public void onPlayerJoin(Player player) {
        // intentionally empty
    }
}
