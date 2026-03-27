package dev.example.supportextender.integration.advanced;

import dev.example.supportextender.integration.baseplugin.BridgeProfileLoader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.bukkit.configuration.file.FileConfiguration;

public final class AdvancedBridgeProfileLoader {
    private AdvancedBridgeProfileLoader() {}

    public static List<AdvancedBridgeSettings> load(FileConfiguration config) {
        List<Map<?, ?>> rawProfiles = config.getMapList("advancedPluginProfiles");
        if (rawProfiles == null || rawProfiles.isEmpty()) {
            return List.of();
        }

        Map<String, AdvancedBridgeSettings> deduplicated = new LinkedHashMap<>();
        for (Map<?, ?> rawProfile : rawProfiles) {
            if (rawProfile == null) {
                continue;
            }

            String pluginName = asString(rawProfile.get("pluginName"));
            if (pluginName == null || pluginName.isBlank()) {
                continue;
            }

            List<String> aliases = asStringList(rawProfile.get("aliases"));
            List<Map<?, ?>> hooks = asMapList(rawProfile.get("hooks"));
            AdvancedBridgeSettings settings = AdvancedBridgeSettings.fromRaw(pluginName, aliases, hooks);
            deduplicated.putIfAbsent(deduplicationKey(settings), settings);
        }
        return List.copyOf(deduplicated.values());
    }

    private static String deduplicationKey(AdvancedBridgeSettings settings) {
        return settings.pluginNameCandidates().stream()
                .map(BridgeProfileLoader::normalizedPluginKey)
                .sorted(Comparator.naturalOrder())
                .collect(Collectors.joining("|"));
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

    private static List<Map<?, ?>> asMapList(Object raw) {
        if (!(raw instanceof List<?> rawList)) {
            return List.of();
        }
        List<Map<?, ?>> values = new ArrayList<>(rawList.size());
        for (Object value : rawList) {
            if (value instanceof Map<?, ?> map) {
                values.add(map);
            }
        }
        return values;
    }
}
