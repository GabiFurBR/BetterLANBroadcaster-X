package com.betterlanbroadcasterx.paper.platform;

import java.util.Objects;
import java.util.function.Predicate;

/**
 * Detects the active runtime environment using official API class markers rather than fragile
 * server name heuristics alone.
 */
public final class RuntimeEnvironmentDetector {

    public static final String FOLIA_REGIONIZED_SERVER_CLASS = "io.papermc.paper.threadedregions.RegionizedServer";
    public static final String PURPUR_CONFIG_CLASS = "org.purpurmc.purpur.PurpurConfig";
    public static final String PAPER_GLOBAL_CONFIG_CLASS = "io.papermc.paper.configuration.GlobalConfiguration";
    public static final String LEGACY_PAPER_CONFIG_CLASS = "com.destroystokyo.paper.PaperConfig";

    private final Predicate<String> classExists;

    public RuntimeEnvironmentDetector() {
        this(RuntimeEnvironmentDetector::isClassPresent);
    }

    public RuntimeEnvironmentDetector(Predicate<String> classExists) {
        this.classExists = Objects.requireNonNull(classExists, "classExists must not be null");
    }

    public ServerRuntimeFlavor detect() {
        if (classExists.test(FOLIA_REGIONIZED_SERVER_CLASS)) {
            return ServerRuntimeFlavor.FOLIA_EXPERIMENTAL;
        }
        if (classExists.test(PURPUR_CONFIG_CLASS)) {
            return ServerRuntimeFlavor.PURPUR;
        }
        if (classExists.test(PAPER_GLOBAL_CONFIG_CLASS) || classExists.test(LEGACY_PAPER_CONFIG_CLASS)) {
            return ServerRuntimeFlavor.PAPER;
        }
        return ServerRuntimeFlavor.BUKKIT_COMPATIBLE;
    }

    private static boolean isClassPresent(String className) {
        try {
            Class.forName(className, false, RuntimeEnvironmentDetector.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError ignored) {
            return false;
        }
    }
}
