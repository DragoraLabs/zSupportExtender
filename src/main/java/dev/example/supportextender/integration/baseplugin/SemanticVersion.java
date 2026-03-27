package dev.example.supportextender.integration.baseplugin;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record SemanticVersion(int major, int minor, int patch) implements Comparable<SemanticVersion> {
    private static final Pattern VERSION_PATTERN =
            Pattern.compile("^(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?.*$");

    public static SemanticVersion parse(String rawVersion) {
        if (rawVersion == null || rawVersion.isBlank()) {
            return new SemanticVersion(0, 0, 0);
        }

        Matcher matcher = VERSION_PATTERN.matcher(rawVersion.trim());
        if (!matcher.matches()) {
            return new SemanticVersion(0, 0, 0);
        }

        int major = parsePart(matcher.group(1));
        int minor = parsePart(matcher.group(2));
        int patch = parsePart(matcher.group(3));
        return new SemanticVersion(major, minor, patch);
    }

    public boolean isAtLeast(SemanticVersion required) {
        return compareTo(required) >= 0;
    }

    public boolean isZero() {
        return major == 0 && minor == 0 && patch == 0;
    }

    @Override
    public int compareTo(SemanticVersion other) {
        if (major != other.major()) {
            return Integer.compare(major, other.major());
        }
        if (minor != other.minor()) {
            return Integer.compare(minor, other.minor());
        }
        return Integer.compare(patch, other.patch());
    }

    private static int parsePart(String value) {
        if (value == null || value.isBlank()) {
            return 0;
        }
        return Integer.parseInt(value);
    }

    @Override
    public String toString() {
        return major + "." + minor + "." + patch;
    }
}
