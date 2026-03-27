package dev.example.supportextender.listener;

import dev.example.supportextender.SupportExtenderPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public final class JoinForwardListener implements Listener {
    private final SupportExtenderPlugin plugin;

    public JoinForwardListener(SupportExtenderPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        plugin.forwardJoin(event.getPlayer());
        plugin.forwardAdvancedJoin(event.getPlayer());
    }
}
