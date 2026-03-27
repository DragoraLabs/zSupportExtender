package dev.example.supportextender.integration.baseplugin;

import org.bukkit.entity.Player;

public interface BasePluginBridge {
    String adapterName();

    String targetVersion();

    boolean isAvailable();

    void onPlayerJoin(Player player);

    default String statusLine() {
        String state = isAvailable() ? "active" : "inactive";
        return adapterName() + " (" + targetVersion() + ", " + state + ")";
    }
}
