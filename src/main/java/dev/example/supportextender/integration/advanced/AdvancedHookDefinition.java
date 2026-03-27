package dev.example.supportextender.integration.advanced;

import java.util.List;
import java.util.stream.Stream;

public record AdvancedHookDefinition(
        AdvancedHookEvent event, AdvancedHookSignature signature, List<String> methodCandidates) {
    private static final List<String> DEFAULT_JOIN_METHODS =
            List.of("onPlayerJoin", "handleJoin", "trackJoin");
    private static final List<String> DEFAULT_QUIT_METHODS =
            List.of("onPlayerQuit", "handleQuit", "trackQuit");
    private static final List<String> DEFAULT_COMMAND_METHODS =
            List.of("onPlayerCommand", "handleCommand", "processCommand");

    public static AdvancedHookDefinition fromRaw(
            AdvancedHookEvent event,
            String signatureRaw,
            List<String> methodCandidatesRaw) {
        if (event == null) {
            throw new IllegalArgumentException("event cannot be null");
        }

        AdvancedHookSignature signature = AdvancedHookSignature.fromRaw(signatureRaw);
        if (signature == null) {
            signature = defaultSignature(event);
        }

        List<String> methodCandidates = sanitizeList(methodCandidatesRaw, defaultMethods(event));
        return new AdvancedHookDefinition(event, signature, methodCandidates);
    }

    public String key() {
        return event.name() + ":" + signature.name();
    }

    private static AdvancedHookSignature defaultSignature(AdvancedHookEvent event) {
        return switch (event) {
            case PLAYER_JOIN, PLAYER_QUIT -> AdvancedHookSignature.PLAYER;
            case PLAYER_COMMAND -> AdvancedHookSignature.PLAYER_AND_MESSAGE;
        };
    }

    private static List<String> defaultMethods(AdvancedHookEvent event) {
        return switch (event) {
            case PLAYER_JOIN -> DEFAULT_JOIN_METHODS;
            case PLAYER_QUIT -> DEFAULT_QUIT_METHODS;
            case PLAYER_COMMAND -> DEFAULT_COMMAND_METHODS;
        };
    }

    private static List<String> sanitizeList(List<String> rawValues, List<String> defaults) {
        List<String> safeValues = rawValues == null ? List.of() : rawValues;
        List<String> sanitized =
                safeValues.stream()
                        .flatMap(value -> value == null ? Stream.empty() : Stream.of(value))
                        .map(String::trim)
                        .filter(value -> !value.isEmpty())
                        .distinct()
                        .toList();
        return sanitized.isEmpty() ? defaults : sanitized;
    }
}
