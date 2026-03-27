package dev.example.supportextender.integration.advanced;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public record AdvancedBridgeSettings(
        String targetPluginName,
        List<String> pluginNameCandidates,
        List<AdvancedHookDefinition> hooks) {
    public static final String DEFAULT_TARGET_PLUGIN = "BasePlugin";

    public static AdvancedBridgeSettings fromRaw(
            String pluginNameRaw, List<String> aliasesRaw, List<Map<?, ?>> hooksRaw) {
        String pluginName = normalize(pluginNameRaw, DEFAULT_TARGET_PLUGIN);
        List<String> aliases = sanitizeList(aliasesRaw, List.of());
        List<String> pluginNameCandidates =
                Stream.concat(Stream.of(pluginName), aliases.stream())
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .distinct()
                        .toList();

        List<AdvancedHookDefinition> hooks = parseHooks(hooksRaw);
        if (hooks.isEmpty()) {
            hooks =
                    List.of(
                            AdvancedHookDefinition.fromRaw(
                                    AdvancedHookEvent.PLAYER_JOIN,
                                    AdvancedHookSignature.PLAYER.name(),
                                    List.of("onPlayerJoin", "handleJoin", "trackJoin")));
        }

        return new AdvancedBridgeSettings(pluginName, pluginNameCandidates, hooks);
    }

    private static List<AdvancedHookDefinition> parseHooks(List<Map<?, ?>> hooksRaw) {
        if (hooksRaw == null || hooksRaw.isEmpty()) {
            return List.of();
        }

        List<AdvancedHookDefinition> hooks = new ArrayList<>(hooksRaw.size());
        for (Map<?, ?> rawHook : hooksRaw) {
            if (rawHook == null) {
                continue;
            }
            AdvancedHookEvent event = AdvancedHookEvent.fromRaw(asString(rawHook.get("event")));
            if (event == null) {
                continue;
            }
            hooks.add(
                    AdvancedHookDefinition.fromRaw(
                            event,
                            asString(rawHook.get("signature")),
                            asStringList(rawHook.get("methodCandidates"))));
        }
        return hooks;
    }

    private static String asString(Object raw) {
        if (raw == null) {
            return null;
        }
        return String.valueOf(raw).trim();
    }

    private static List<String> asStringList(Object raw) {
        if (!(raw instanceof List<?> rawList)) {
            return List.of();
        }
        List<String> values = new ArrayList<>(rawList.size());
        for (Object value : rawList) {
            if (value == null) {
                continue;
            }
            String text = String.valueOf(value).trim();
            if (!text.isEmpty()) {
                values.add(text);
            }
        }
        return values;
    }

    private static String normalize(String value, String defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return value.trim();
    }

    private static List<String> sanitizeList(List<String> values, List<String> defaults) {
        List<String> safeValues = values == null ? List.of() : values;
        List<String> sanitized =
                safeValues.stream().map(String::trim).filter(value -> !value.isEmpty()).distinct().toList();
        return sanitized.isEmpty() ? defaults : sanitized;
    }
}
