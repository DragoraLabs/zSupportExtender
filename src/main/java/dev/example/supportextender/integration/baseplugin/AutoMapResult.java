package dev.example.supportextender.integration.baseplugin;

import java.util.List;

public record AutoMapResult(
        int scannedPluginCount,
        int addedProfileCount,
        int updatedProfileCount,
        int addedVersionMappingCount,
        List<String> changedPluginNames,
        boolean changedConfig) {}
