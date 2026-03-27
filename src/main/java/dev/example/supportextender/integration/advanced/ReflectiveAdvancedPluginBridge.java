package dev.example.supportextender.integration.advanced;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class ReflectiveAdvancedPluginBridge implements AdvancedPluginBridge {
    private final Plugin targetPlugin;
    private final String targetVersion;
    private final Logger logger;
    private final List<ResolvedAdvancedHook> joinHooks;
    private final List<ResolvedAdvancedHook> quitHooks;
    private final List<ResolvedAdvancedHook> commandHooks;
    private final Set<ResolvedAdvancedHook> disabledHooks = ConcurrentHashMap.newKeySet();

    public ReflectiveAdvancedPluginBridge(
            Plugin targetPlugin, String targetVersion, Logger logger, List<ResolvedAdvancedHook> hooks) {
        this.targetPlugin = targetPlugin;
        this.targetVersion = targetVersion;
        this.logger = logger;
        this.joinHooks = filter(hooks, AdvancedHookEvent.PLAYER_JOIN);
        this.quitHooks = filter(hooks, AdvancedHookEvent.PLAYER_QUIT);
        this.commandHooks = filter(hooks, AdvancedHookEvent.PLAYER_COMMAND);
    }

    @Override
    public String adapterName() {
        return "advanced-reflective";
    }

    @Override
    public String targetVersion() {
        return targetVersion;
    }

    @Override
    public boolean isAvailable() {
        return enabledHookCount() > 0;
    }

    @Override
    public void onPlayerJoin(Player player) {
        invokeHooks(joinHooks, player, "");
    }

    @Override
    public void onPlayerQuit(Player player) {
        invokeHooks(quitHooks, player, "");
    }

    @Override
    public void onPlayerCommand(Player player, String commandLine) {
        invokeHooks(commandHooks, player, commandLine == null ? "" : commandLine);
    }

    private void invokeHooks(List<ResolvedAdvancedHook> hooks, Player player, String message) {
        for (ResolvedAdvancedHook hook : hooks) {
            if (disabledHooks.contains(hook)) {
                continue;
            }
            try {
                invokeHook(hook, player, message);
            } catch (Throwable throwable) {
                disabledHooks.add(hook);
                logger.log(
                        Level.WARNING,
                        "Disabling advanced hook '"
                                + hook.methodName()
                                + "' for plugin "
                                + targetPlugin.getName()
                                + " after invocation failure.",
                        throwable);
            }
        }
    }

    private void invokeHook(ResolvedAdvancedHook hook, Player player, String message) throws Throwable {
        switch (hook.signature()) {
            case AUTO -> invokeAuto(hook, player, message);
            case PLAYER -> hook.methodHandle().invoke(targetPlugin, player);
            case UUID_NAME ->
                    hook.methodHandle().invoke(targetPlugin, player.getUniqueId(), player.getName());
            case PLAYER_AND_MESSAGE -> hook.methodHandle().invoke(targetPlugin, player, message);
            case MESSAGE_ONLY -> hook.methodHandle().invoke(targetPlugin, message);
            case NONE -> hook.methodHandle().invoke(targetPlugin);
        }
    }

    private void invokeAuto(ResolvedAdvancedHook hook, Player player, String message) throws Throwable {
        Object[] args = buildAutoArguments(hook, player, message);
        if (args == null) {
            throw new IllegalStateException(
                    "Could not adapt AUTO hook parameters for " + hook.methodName());
        }

        List<Object> invokeArgs = new ArrayList<>(args.length + 1);
        invokeArgs.add(targetPlugin);
        invokeArgs.addAll(Arrays.asList(args));
        hook.methodHandle().invokeWithArguments(invokeArgs);
    }

    private Object[] buildAutoArguments(ResolvedAdvancedHook hook, Player player, String message) {
        Class<?>[] parameterTypes = hook.parameterTypes();
        Object[] args = new Object[parameterTypes.length];
        for (int i = 0; i < parameterTypes.length; i++) {
            Object value = mapAutoValue(hook.event(), parameterTypes[i], player, message);
            if (value == Unmapped.INSTANCE) {
                return null;
            }
            args[i] = value;
        }
        return args;
    }

    private Object mapAutoValue(
            AdvancedHookEvent event, Class<?> type, Player player, String message) {
        if (Player.class.isAssignableFrom(type)
                || CommandSender.class.isAssignableFrom(type)
                || OfflinePlayer.class.isAssignableFrom(type)) {
            return player;
        }
        if (java.util.UUID.class.isAssignableFrom(type)) {
            return player.getUniqueId();
        }
        if (String.class.equals(type)) {
            if (event == AdvancedHookEvent.PLAYER_COMMAND) {
                return message;
            }
            return player.getName();
        }
        if (boolean.class.equals(type) || Boolean.class.equals(type)) {
            return Boolean.TRUE;
        }
        if (int.class.equals(type) || Integer.class.equals(type)) {
            return event == AdvancedHookEvent.PLAYER_COMMAND ? message.length() : 0;
        }
        if (long.class.equals(type) || Long.class.equals(type)) {
            return System.currentTimeMillis();
        }
        if (type.isEnum()) {
            Object[] constants = type.getEnumConstants();
            if (constants != null && constants.length > 0) {
                return constants[0];
            }
        }
        return Unmapped.INSTANCE;
    }

    private int enabledHookCount() {
        int enabled = 0;
        enabled += countEnabled(joinHooks);
        enabled += countEnabled(quitHooks);
        enabled += countEnabled(commandHooks);
        return enabled;
    }

    private int countEnabled(List<ResolvedAdvancedHook> hooks) {
        int count = 0;
        for (ResolvedAdvancedHook hook : hooks) {
            if (!disabledHooks.contains(hook)) {
                count++;
            }
        }
        return count;
    }

    private static List<ResolvedAdvancedHook> filter(
            List<ResolvedAdvancedHook> hooks, AdvancedHookEvent event) {
        List<ResolvedAdvancedHook> values = new ArrayList<>();
        for (ResolvedAdvancedHook hook : hooks) {
            if (hook.event() == event) {
                values.add(hook);
            }
        }
        return List.copyOf(values);
    }

    private enum Unmapped {
        INSTANCE
    }
}
