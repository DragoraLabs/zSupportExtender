package dev.example.supportextender;

import dev.example.supportextender.command.SupportExtenderCommand;
import dev.example.supportextender.integration.advanced.AdvancedAutoMapResult;
import dev.example.supportextender.integration.advanced.AdvancedBridgeBinding;
import dev.example.supportextender.integration.advanced.AdvancedBridgeProfileLoader;
import dev.example.supportextender.integration.advanced.AdvancedBridgeSettings;
import dev.example.supportextender.integration.advanced.AdvancedPluginBridge;
import dev.example.supportextender.integration.advanced.AdvancedPluginBridgeFactory;
import dev.example.supportextender.integration.advanced.AdvancedProfileAutoMapper;
import dev.example.supportextender.integration.baseplugin.AutoMapResult;
import dev.example.supportextender.integration.baseplugin.AutoMapSettings;
import dev.example.supportextender.integration.baseplugin.BasePluginBridge;
import dev.example.supportextender.integration.baseplugin.BasePluginBridgeFactory;
import dev.example.supportextender.integration.baseplugin.BridgeBinding;
import dev.example.supportextender.integration.baseplugin.BridgeProfileLoader;
import dev.example.supportextender.integration.baseplugin.BridgeSettings;
import dev.example.supportextender.integration.baseplugin.PluginProfileAutoMapper;
import dev.example.supportextender.integration.baseplugin.RuntimeCompatibilitySettings;
import dev.example.supportextender.integration.baseplugin.SemanticVersion;
import dev.example.supportextender.listener.AdvancedHookForwardListener;
import dev.example.supportextender.listener.JoinForwardListener;
import dev.example.supportextender.listener.PluginLifecycleListener;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.entity.Player;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class SupportExtenderPlugin extends JavaPlugin {
    private RuntimeCompatibilitySettings runtimeCompatibilitySettings;
    private AutoMapSettings autoMapSettings;
    private PluginProfileAutoMapper autoMapper;
    private AdvancedProfileAutoMapper advancedAutoMapper;
    private boolean advancedCompatEnabled;
    private List<BridgeSettings> bridgeProfiles = List.of();
    private List<BridgeBinding> bridgeBindings = List.of();
    private List<BridgeBinding> activeBridgeBindings = List.of();
    private List<AdvancedBridgeSettings> advancedBridgeProfiles = List.of();
    private List<AdvancedBridgeBinding> advancedBridgeBindings = List.of();
    private List<AdvancedBridgeBinding> activeAdvancedBridgeBindings = List.of();
    private Set<String> watchedPlugins = Set.of();
    private String serverPaperVersionRaw;
    private SemanticVersion serverPaperVersion;
    private boolean restartScheduled;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        runtimeCompatibilitySettings = RuntimeCompatibilitySettings.fromConfig(getConfig());
        autoMapSettings = AutoMapSettings.fromConfig(getConfig());
        autoMapper = new PluginProfileAutoMapper(this);
        advancedAutoMapper = new AdvancedProfileAutoMapper(this);
        advancedCompatEnabled = getConfig().getBoolean("advancedCompat.enabled", true);
        detectServerPaperVersion();
        if (!validateServerCompatibility()) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        refreshBridgeProfilesFromConfig();
        if (autoMapSettings.enabled() && autoMapSettings.runOnStartup()) {
            AutoMapResult autoMapResult = runAutoMap();
            int changedProfiles =
                    autoMapResult.addedProfileCount() + autoMapResult.updatedProfileCount();
            if (changedProfiles > 0) {
                String changedSummary = summarizeNames(autoMapResult.changedPluginNames(), 20);
                getLogger().info(
                        "Auto-map changed "
                                + changedProfiles
                                + " profile(s), including "
                                + autoMapResult.addedVersionMappingCount()
                                + " new mappings/hooks: "
                                + changedSummary);
                if (autoMapSettings.restartAfterStartupAutoMap()) {
                    scheduleServerRestart("startup auto-map");
                }
            }
        } else {
            reloadAllBridges();
        }

        PluginCommand statusCommand = getCommand("zsupportextender");
        if (statusCommand == null) {
            statusCommand = getCommand("supportextender");
        }
        if (statusCommand == null) {
            getLogger().warning("Command 'zsupportextender' is missing from plugin.yml.");
        } else {
            statusCommand.setExecutor(new SupportExtenderCommand(this));
        }

        getServer().getPluginManager().registerEvents(new JoinForwardListener(this), this);
        getServer().getPluginManager().registerEvents(new AdvancedHookForwardListener(this), this);
        getServer().getPluginManager().registerEvents(new PluginLifecycleListener(this), this);
    }

    public void reloadAllBridges() {
        reloadBridge();
        reloadAdvancedBridge();
    }

    public void reloadBridge() {
        List<BridgeBinding> resolvedBindings = new ArrayList<>(bridgeProfiles.size());
        for (BridgeSettings settings : bridgeProfiles) {
            BasePluginBridge bridge = BasePluginBridgeFactory.create(this, settings);
            resolvedBindings.add(new BridgeBinding(settings.targetPluginName(), bridge));
        }
        bridgeBindings = List.copyOf(resolvedBindings);
        activeBridgeBindings =
                bridgeBindings.stream().filter(BridgeBinding::isActive).toList();
        long active = activeBridgeBindings.size();
        getLogger().info(
                "Loaded bridge profiles: " + active + "/" + bridgeBindings.size() + " active.");
    }

    public void reloadAdvancedBridge() {
        if (!advancedCompatEnabled) {
            advancedBridgeBindings = List.of();
            activeAdvancedBridgeBindings = List.of();
            return;
        }

        List<AdvancedBridgeBinding> resolved = new ArrayList<>(advancedBridgeProfiles.size());
        for (AdvancedBridgeSettings settings : advancedBridgeProfiles) {
            AdvancedPluginBridge bridge = AdvancedPluginBridgeFactory.create(this, settings);
            resolved.add(new AdvancedBridgeBinding(settings.targetPluginName(), bridge));
        }
        advancedBridgeBindings = List.copyOf(resolved);
        activeAdvancedBridgeBindings =
                advancedBridgeBindings.stream().filter(AdvancedBridgeBinding::isActive).toList();
        long active = activeAdvancedBridgeBindings.size();
        getLogger().info(
                "Loaded advanced profiles: "
                        + active
                        + "/"
                        + advancedBridgeBindings.size()
                        + " active.");
    }

    public List<BridgeBinding> bridgeBindings() {
        return bridgeBindings;
    }

    public List<BridgeBinding> activeBridgeBindings() {
        return activeBridgeBindings;
    }

    public List<AdvancedBridgeBinding> advancedBridgeBindings() {
        return advancedBridgeBindings;
    }

    public List<AdvancedBridgeBinding> activeAdvancedBridgeBindings() {
        return activeAdvancedBridgeBindings;
    }

    public boolean advancedCompatEnabled() {
        return advancedCompatEnabled;
    }

    public AutoMapSettings autoMapSettings() {
        return autoMapSettings;
    }

    public AutoMapResult runAutoMap() {
        AutoMapResult baseResult =
                autoMapper.generateAndPersistMissingProfiles(bridgeProfiles, autoMapSettings);
        AdvancedAutoMapResult advancedResult =
                advancedCompatEnabled
                        ? advancedAutoMapper.generateAndPersistMissingProfiles(autoMapSettings)
                        : new AdvancedAutoMapResult(0, 0, 0, 0, List.of(), false);

        if (baseResult.changedConfig() || advancedResult.changedConfig()) {
            reloadConfig();
            runtimeCompatibilitySettings = RuntimeCompatibilitySettings.fromConfig(getConfig());
            autoMapSettings = AutoMapSettings.fromConfig(getConfig());
            advancedCompatEnabled = getConfig().getBoolean("advancedCompat.enabled", true);
        }
        refreshBridgeProfilesFromConfig();
        reloadAllBridges();
        return mergeAutoMapResults(baseResult, advancedResult);
    }

    public boolean scheduleServerRestart(String reason) {
        if (restartScheduled) {
            return false;
        }

        restartScheduled = true;
        getLogger().warning("Scheduling server restart in 1 second (" + reason + ").");
        getServer().getScheduler().runTaskLater(this, () -> executeRestart(reason), 20L);
        return true;
    }

    public void forwardJoin(Player player) {
        for (BridgeBinding binding : activeBridgeBindings) {
            binding.bridge().onPlayerJoin(player);
        }
    }

    public void forwardAdvancedJoin(Player player) {
        for (AdvancedBridgeBinding binding : activeAdvancedBridgeBindings) {
            binding.bridge().onPlayerJoin(player);
        }
    }

    public void forwardAdvancedQuit(Player player) {
        for (AdvancedBridgeBinding binding : activeAdvancedBridgeBindings) {
            binding.bridge().onPlayerQuit(player);
        }
    }

    public void forwardAdvancedCommand(Player player, String commandLine) {
        for (AdvancedBridgeBinding binding : activeAdvancedBridgeBindings) {
            binding.bridge().onPlayerCommand(player, commandLine);
        }
    }

    public boolean watchesPlugin(String pluginName) {
        return watchedPlugins.contains(BridgeProfileLoader.normalizedPluginKey(pluginName));
    }

    public RuntimeCompatibilitySettings runtimeCompatibilitySettings() {
        return runtimeCompatibilitySettings;
    }

    public String serverPaperVersionRaw() {
        return serverPaperVersionRaw;
    }

    private void executeRestart(String reason) {
        String restartCommand = autoMapSettings.restartCommand();
        boolean dispatched =
                getServer().dispatchCommand(getServer().getConsoleSender(), restartCommand);
        if (dispatched) {
            getLogger().warning(
                    "Restart command '" + restartCommand + "' dispatched (" + reason + ").");
            return;
        }

        getLogger().warning(
                "Restart command '"
                        + restartCommand
                        + "' failed. Check if your restart plugin is installed.");
        if (autoMapSettings.hardShutdownIfRestartCommandFails()) {
            getLogger().warning("Falling back to hard shutdown.");
            getServer().shutdown();
            return;
        }

        restartScheduled = false;
    }

    private static String summarizeNames(List<String> names, int maxItems) {
        if (names.isEmpty()) {
            return "none";
        }
        int limit = Math.min(maxItems, names.size());
        String shown = String.join(", ", names.subList(0, limit));
        if (names.size() > limit) {
            return shown + " ... (+" + (names.size() - limit) + " more)";
        }
        return shown;
    }

    private void refreshBridgeProfilesFromConfig() {
        bridgeProfiles = BridgeProfileLoader.load(getConfig());
        advancedCompatEnabled = getConfig().getBoolean("advancedCompat.enabled", true);
        advancedBridgeProfiles =
                advancedCompatEnabled ? AdvancedBridgeProfileLoader.load(getConfig()) : List.of();

        Set<String> watched = new LinkedHashSet<>();
        watched.addAll(
                bridgeProfiles.stream()
                        .flatMap(settings -> settings.pluginNameCandidates().stream())
                        .map(BridgeProfileLoader::normalizedPluginKey)
                        .collect(Collectors.toSet()));
        watched.addAll(
                advancedBridgeProfiles.stream()
                        .flatMap(settings -> settings.pluginNameCandidates().stream())
                        .map(BridgeProfileLoader::normalizedPluginKey)
                        .collect(Collectors.toSet()));
        watchedPlugins = Set.copyOf(watched);
    }

    private static AutoMapResult mergeAutoMapResults(
            AutoMapResult baseResult, AdvancedAutoMapResult advancedResult) {
        Set<String> changed = new LinkedHashSet<>(baseResult.changedPluginNames());
        changed.addAll(advancedResult.changedPluginNames());
        return new AutoMapResult(
                Math.max(baseResult.scannedPluginCount(), advancedResult.scannedPluginCount()),
                baseResult.addedProfileCount() + advancedResult.addedProfileCount(),
                baseResult.updatedProfileCount() + advancedResult.updatedProfileCount(),
                baseResult.addedVersionMappingCount() + advancedResult.addedHookCount(),
                List.copyOf(changed),
                baseResult.changedConfig() || advancedResult.changedConfig());
    }

    private void detectServerPaperVersion() {
        serverPaperVersionRaw = readMinecraftVersionReflective();
        serverPaperVersion = SemanticVersion.parse(serverPaperVersionRaw);
        if (!serverPaperVersion.isZero()) {
            return;
        }

        String bukkitVersion = getServer().getBukkitVersion();
        serverPaperVersionRaw = bukkitVersion == null ? "unknown" : bukkitVersion;
        serverPaperVersion = SemanticVersion.parse(serverPaperVersionRaw);
    }

    private boolean validateServerCompatibility() {
        if (serverPaperVersion.isZero()) {
            getLogger().warning(
                    "Could not parse server version from '"
                            + serverPaperVersionRaw
                            + "'. Continuing in best-effort mode.");
            return true;
        }

        SemanticVersion minSupported = runtimeCompatibilitySettings.minPaperVersion();
        if (serverPaperVersion.compareTo(minSupported) < 0) {
            getLogger().severe(
                    "Paper "
                            + serverPaperVersionRaw
                            + " is below minimum supported version "
                            + minSupported
                            + ". Plugin will disable.");
            return false;
        }

        SemanticVersion maxTested = runtimeCompatibilitySettings.maxTestedPaperVersion();
        if (serverPaperVersion.compareTo(maxTested) > 0) {
            getLogger().warning(
                    "Paper "
                            + serverPaperVersionRaw
                            + " is newer than max tested version "
                            + maxTested
                            + ". Running in best-effort mode.");
        }
        return true;
    }

    private String readMinecraftVersionReflective() {
        try {
            Object value = getServer().getClass().getMethod("getMinecraftVersion").invoke(getServer());
            if (value instanceof String version && !version.isBlank()) {
                return version;
            }
        } catch (ReflectiveOperationException ignored) {
            // older API surface, fallback below
        }
        return "";
    }
}
