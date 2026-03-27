package dev.example.supportextender.integration.advanced;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

final class AdvancedMethodResolver {
    private AdvancedMethodResolver() {}

    static @Nullable ResolvedAdvancedHook resolve(
            Class<?> ownerClass, AdvancedHookDefinition hookDefinition) {
        for (String methodName : hookDefinition.methodCandidates()) {
            ResolvedAdvancedHook resolved = resolve(ownerClass, hookDefinition, methodName);
            if (resolved != null) {
                return resolved;
            }
        }
        return null;
    }

    private static @Nullable ResolvedAdvancedHook resolve(
            Class<?> ownerClass, AdvancedHookDefinition hookDefinition, String methodName) {
        if (hookDefinition.signature() == AdvancedHookSignature.AUTO) {
            Method autoMethod = findAutoMethod(ownerClass, hookDefinition.event(), methodName);
            if (autoMethod == null) {
                return null;
            }
            try {
                MethodHandle handle = MethodHandles.publicLookup().unreflect(autoMethod);
                return new ResolvedAdvancedHook(
                        methodName,
                        handle,
                        hookDefinition.event(),
                        hookDefinition.signature(),
                        autoMethod.getParameterTypes());
            } catch (IllegalAccessException ignored) {
                return null;
            }
        }

        try {
            Method method = ownerClass.getMethod(methodName, hookDefinition.signature().parameterTypes());
            MethodHandle handle = MethodHandles.publicLookup().unreflect(method);
            return new ResolvedAdvancedHook(
                    methodName,
                    handle,
                    hookDefinition.event(),
                    hookDefinition.signature(),
                    method.getParameterTypes());
        } catch (NoSuchMethodException | IllegalAccessException ignored) {
            return null;
        }
    }

    private static @Nullable Method findAutoMethod(
            Class<?> ownerClass, AdvancedHookEvent event, String methodName) {
        List<Method> candidates = new ArrayList<>();
        for (Method method : ownerClass.getMethods()) {
            if (!method.getName().equals(methodName)) {
                continue;
            }
            if (isAutoCompatible(event, method.getParameterTypes())) {
                candidates.add(method);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }

        return candidates.stream()
                .sorted(
                        Comparator.comparingInt(
                                        (Method method) ->
                                                autoMethodScore(event, method.getParameterTypes()))
                                .reversed()
                                .thenComparing(Method::toGenericString))
                .findFirst()
                .orElse(null);
    }

    private static boolean isAutoCompatible(AdvancedHookEvent event, Class<?>[] parameters) {
        if (parameters.length > 5) {
            return false;
        }
        for (Class<?> parameter : parameters) {
            if (!isSupportedParameter(event, parameter)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isSupportedParameter(AdvancedHookEvent event, Class<?> parameter) {
        if (Player.class.isAssignableFrom(parameter)
                || CommandSender.class.isAssignableFrom(parameter)
                || OfflinePlayer.class.isAssignableFrom(parameter)
                || UUID.class.isAssignableFrom(parameter)
                || String.class.equals(parameter)
                || boolean.class.equals(parameter)
                || Boolean.class.equals(parameter)
                || int.class.equals(parameter)
                || Integer.class.equals(parameter)
                || long.class.equals(parameter)
                || Long.class.equals(parameter)) {
            return true;
        }
        return parameter.isEnum() && event == AdvancedHookEvent.PLAYER_COMMAND;
    }

    private static int autoMethodScore(AdvancedHookEvent event, Class<?>[] parameters) {
        int score = 0;
        for (Class<?> parameter : parameters) {
            if (Player.class.isAssignableFrom(parameter)) {
                score += 30;
            } else if (CommandSender.class.isAssignableFrom(parameter)
                    || OfflinePlayer.class.isAssignableFrom(parameter)) {
                score += 24;
            } else if (UUID.class.isAssignableFrom(parameter)) {
                score += 22;
            } else if (String.class.equals(parameter)) {
                score += event == AdvancedHookEvent.PLAYER_COMMAND ? 20 : 14;
            } else if (boolean.class.equals(parameter) || Boolean.class.equals(parameter)) {
                score += 8;
            } else if (int.class.equals(parameter)
                    || Integer.class.equals(parameter)
                    || long.class.equals(parameter)
                    || Long.class.equals(parameter)) {
                score += 6;
            } else if (parameter.isEnum()) {
                score += 4;
            }
        }
        score -= Math.max(0, parameters.length - 3) * 2;
        return score;
    }
}
