package com.betterlanbroadcasterx.core.update;

import java.util.regex.Pattern;

/**
 * Compares dotted version numbers such as {@code 2.2.0}.
 */
final class VersionNumber {

    private static final Pattern SUPPORTED = Pattern.compile("\\d{1,9}(\\.\\d{1,9})*");

    private VersionNumber() {
    }

    /**
     * Returns whether {@code candidate} is newer than {@code current}. Suffixes such as {@code -SNAPSHOT}
     * are ignored, and versions that are not numeric are never considered newer.
     */
    static boolean isNewer(String candidate, String current) {
        String[] left = parts(candidate);
        String[] right = parts(current);
        if (left == null || right == null) {
            return false;
        }
        for (int index = 0; index < Math.max(left.length, right.length); index++) {
            int difference = Integer.compare(part(left, index), part(right, index));
            if (difference != 0) {
                return difference > 0;
            }
        }
        return false;
    }

    private static String[] parts(String version) {
        String numeric = version.trim().split("[-+]", 2)[0];
        return SUPPORTED.matcher(numeric).matches() ? numeric.split("\\.") : null;
    }

    private static int part(String[] parts, int index) {
        return index < parts.length ? Integer.parseInt(parts[index]) : 0;
    }
}
