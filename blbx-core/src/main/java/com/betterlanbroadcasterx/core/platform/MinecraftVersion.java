package com.betterlanbroadcasterx.core.platform;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the Minecraft release out of the version strings servers report.
 */
public final class MinecraftVersion {

    private static final Pattern RELEASE_NUMBER = Pattern.compile("^\\d+(?:\\.\\d+)+");

    private MinecraftVersion() {
    }

    /**
     * @param version version in any platform format, for example {@code "1.21.11-R0.1-SNAPSHOT"}
     * @return the release number, for example {@code "1.21.11"}, or {@code null} if there is none
     */
    public static String releaseNumber(String version) {
        if (version == null) {
            return null;
        }
        Matcher matcher = RELEASE_NUMBER.matcher(version.trim());
        return matcher.find() ? matcher.group() : null;
    }
}
