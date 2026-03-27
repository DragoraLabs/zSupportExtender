package dev.example.supportextender.listener;

import dev.example.supportextender.SupportExtenderPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class AdvancedHookForwardListener implements Listener {
    private final SupportExtenderPlugin plugin;

    public AdvancedHookForwardListener(SupportExtenderPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        plugin.forwardAdvancedQuit(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        plugin.forwardAdvancedCommand(event.getPlayer(), event.getMessage());
    }
}
