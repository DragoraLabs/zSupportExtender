package dev.example.supportextender.listener;

import dev.example.supportextender.SupportExtenderPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;

public final class PluginLifecycleListener implements Listener {
    private final SupportExtenderPlugin plugin;

    public PluginLifecycleListener(SupportExtenderPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPluginEnable(PluginEnableEvent event) {
        if (plugin.watchesPlugin(event.getPlugin().getName())) {
            plugin.reloadAllBridges();
        }
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        if (plugin.watchesPlugin(event.getPlugin().getName())) {
            plugin.reloadAllBridges();
        }
    }
}
