package dev.example.supportextender.integration.advanced;

import java.lang.invoke.MethodHandle;

public record ResolvedAdvancedHook(
        String methodName,
        MethodHandle methodHandle,
        AdvancedHookEvent event,
        AdvancedHookSignature signature,
        Class<?>[] parameterTypes) {}
