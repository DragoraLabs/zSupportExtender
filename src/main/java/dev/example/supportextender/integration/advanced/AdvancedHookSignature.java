package dev.example.supportextender.integration.advanced;

import java.util.Locale;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

public enum AdvancedHookSignature {
    AUTO(new Class<?>[] {}),
    PLAYER(new Class<?>[] {Player.class}),
    UUID_NAME(new Class<?>[] {UUID.class, String.class}),
    PLAYER_AND_MESSAGE(new Class<?>[] {Player.class, String.class}),
    MESSAGE_ONLY(new Class<?>[] {String.class}),
    NONE(new Class<?>[] {});

    private final Class<?>[] parameterTypes;

    AdvancedHookSignature(Class<?>[] parameterTypes) {
        this.parameterTypes = parameterTypes;
    }

    public Class<?>[] parameterTypes() {
        return parameterTypes;
    }

    public static @Nullable AdvancedHookSignature fromRaw(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }

        String normalized = rawValue.trim().toUpperCase(Locale.ROOT);
        try {
            return AdvancedHookSignature.valueOf(normalized);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
