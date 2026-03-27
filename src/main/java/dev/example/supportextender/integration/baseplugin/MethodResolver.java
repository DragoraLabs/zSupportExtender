package dev.example.supportextender.integration.baseplugin;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.List;
import org.jetbrains.annotations.Nullable;

final class MethodResolver {
    private MethodResolver() {}

    static @Nullable MethodHandle findVirtual(
            Class<?> ownerClass, List<String> methodNames, Class<?>... parameterTypes) {
        for (String methodName : methodNames) {
            MethodHandle handle = findVirtual(ownerClass, methodName, parameterTypes);
            if (handle != null) {
                return handle;
            }
        }
        return null;
    }

    private static @Nullable MethodHandle findVirtual(
            Class<?> ownerClass, String methodName, Class<?>... parameterTypes) {
        try {
            Method method = ownerClass.getMethod(methodName, parameterTypes);
            return MethodHandles.publicLookup().unreflect(method);
        } catch (NoSuchMethodException | IllegalAccessException ignored) {
            return null;
        }
    }
}
