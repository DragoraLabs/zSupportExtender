package dev.example.supportextender.integration.advanced;

import org.bukkit.entity.Player;

public interface AdvancedPluginBridge {
    String adapterName();

    String targetVersion();

    boolean isAvailable();

    void onPlayerJoin(Player player);

    void onPlayerQuit(Player player);

    void onPlayerCommand(Player player, String commandLine);

    default String statusLine() {
        String state = isAvailable() ? "active" : "inactive";
        return adapterName() + " (" + targetVersion() + ", " + state + ")";
    }
}
