package dev.example.supportextender.command;

import dev.example.supportextender.SupportExtenderPlugin;
import dev.example.supportextender.integration.advanced.AdvancedBridgeBinding;
import dev.example.supportextender.integration.baseplugin.AutoMapResult;
import dev.example.supportextender.integration.baseplugin.BridgeBinding;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

public final class SupportExtenderCommand implements CommandExecutor {
    private final SupportExtenderPlugin plugin;

    public SupportExtenderCommand(SupportExtenderPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("automap")) {
            return handleAutoMap(sender, args);
        }

        List<BridgeBinding> bindings = plugin.bridgeBindings();
        List<BridgeBinding> activeBindings = plugin.activeBridgeBindings();
        List<AdvancedBridgeBinding> advancedBindings = plugin.advancedBridgeBindings();
        List<AdvancedBridgeBinding> activeAdvancedBindings = plugin.activeAdvancedBridgeBindings();
        sender.sendMessage(
                Component.text(
                        "Server: "
                                + plugin.serverPaperVersionRaw()
                                + " | Base bridges: "
                                + activeBindings.size()
                                + "/"
                                + bindings.size()
                                + " | Advanced bridges: "
                                + activeAdvancedBindings.size()
                                + "/"
                                + advancedBindings.size()
                                + " (enabled="
                                + plugin.advancedCompatEnabled()
                                + ")"));

        if (args.length > 0 && args[0].equalsIgnoreCase("list")) {
            boolean advanced = args.length > 1 && args[1].equalsIgnoreCase("advanced");
            if (advanced) {
                int maxLines = Math.min(advancedBindings.size(), 20);
                for (int i = 0; i < maxLines; i++) {
                    sender.sendMessage(Component.text("- " + advancedBindings.get(i).statusLine()));
                }
                if (advancedBindings.size() > maxLines) {
                    sender.sendMessage(
                            Component.text(
                                    "...and "
                                            + (advancedBindings.size() - maxLines)
                                            + " more advanced profiles."));
                }
            } else {
                int maxLines = Math.min(bindings.size(), 20);
                for (int i = 0; i < maxLines; i++) {
                    sender.sendMessage(Component.text("- " + bindings.get(i).statusLine()));
                }
                if (bindings.size() > maxLines) {
                    sender.sendMessage(
                            Component.text(
                                    "...and "
                                            + (bindings.size() - maxLines)
                                            + " more base profiles."));
                }
            }
        }
        return true;
    }

    private boolean handleAutoMap(CommandSender sender, String[] args) {
        if (!sender.hasPermission("zsupportextender.admin")) {
            sender.sendMessage(Component.text("You need zsupportextender.admin permission."));
            return true;
        }

        boolean forceRestart = args.length > 1 && args[1].equalsIgnoreCase("restart");
        AutoMapResult result = plugin.runAutoMap();

        int changedProfiles = result.addedProfileCount() + result.updatedProfileCount();
        sender.sendMessage(
                Component.text(
                        "Auto-map scanned "
                                + result.scannedPluginCount()
                                + " plugins, changed "
                                + changedProfiles
                                + " profile(s), and added "
                                + result.addedVersionMappingCount()
                                + " mapping/hook(s)."));

        if (!result.changedPluginNames().isEmpty()) {
            int maxLines = Math.min(result.changedPluginNames().size(), 20);
            for (int i = 0; i < maxLines; i++) {
                sender.sendMessage(Component.text("+ " + result.changedPluginNames().get(i)));
            }
            if (result.changedPluginNames().size() > maxLines) {
                sender.sendMessage(
                        Component.text(
                                "...and "
                                        + (result.changedPluginNames().size() - maxLines)
                                        + " more mapped plugins."));
            }
        }

        boolean shouldRestart =
                forceRestart
                        || (changedProfiles > 0
                                && plugin.autoMapSettings().restartAfterCommandAutoMap());
        if (shouldRestart) {
            boolean scheduled = plugin.scheduleServerRestart("command auto-map");
            if (scheduled) {
                sender.sendMessage(
                        Component.text("Server restart scheduled to apply generated mappings."));
            } else {
                sender.sendMessage(
                        Component.text("Restart already scheduled. Wait for the restart cycle."));
            }
        } else if (changedProfiles > 0) {
            sender.sendMessage(Component.text("Run /zsupportextender automap restart to restart now."));
        }

        return true;
    }
}
