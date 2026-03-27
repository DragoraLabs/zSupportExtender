package dev.example.supportextender.integration.advanced;

public record AdvancedBridgeBinding(String pluginName, AdvancedPluginBridge bridge) {
    public boolean isActive() {
        return bridge.isAvailable();
    }

    public String statusLine() {
        return pluginName + ": " + bridge.statusLine();
    }
}
