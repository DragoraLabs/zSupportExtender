package dev.example.supportextender.integration.baseplugin;

public record BridgeBinding(String pluginName, BasePluginBridge bridge) {
    public boolean isActive() {
        return bridge.isAvailable();
    }

    public String statusLine() {
        return pluginName + ": " + bridge.statusLine();
    }
}
