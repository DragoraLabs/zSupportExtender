package dev.example.supportextender.integration.advanced;

import java.util.List;

public record AdvancedAutoMapResult(
        int scannedPluginCount,
        int addedProfileCount,
        int updatedProfileCount,
        int addedHookCount,
        List<String> changedPluginNames,
        boolean changedConfig) {}
