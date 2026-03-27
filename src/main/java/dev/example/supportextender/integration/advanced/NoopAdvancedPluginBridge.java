package dev.example.supportextender.integration.advanced;

import org.bukkit.entity.Player;

public final class NoopAdvancedPluginBridge implements AdvancedPluginBridge {
    private final String reason;
    private final String targetVersion;

    public NoopAdvancedPluginBridge(String reason, String targetVersion) {
        this.reason = reason;
        this.targetVersion = targetVersion;
    }

    @Override
    public String adapterName() {
        return "advanced-none";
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
        // no-op
    }

    @Override
    public void onPlayerQuit(Player player) {
        // no-op
    }

    @Override
    public void onPlayerCommand(Player player, String commandLine) {
        // no-op
    }
}
