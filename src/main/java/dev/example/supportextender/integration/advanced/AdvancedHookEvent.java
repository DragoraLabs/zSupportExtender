package dev.example.supportextender.integration.advanced;

import java.util.Locale;
import org.jetbrains.annotations.Nullable;

public enum AdvancedHookEvent {
    PLAYER_JOIN,
    PLAYER_QUIT,
    PLAYER_COMMAND;

    public static @Nullable AdvancedHookEvent fromRaw(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }
        String normalized = rawValue.trim().toUpperCase(Locale.ROOT);
        try {
            return AdvancedHookEvent.valueOf(normalized);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
