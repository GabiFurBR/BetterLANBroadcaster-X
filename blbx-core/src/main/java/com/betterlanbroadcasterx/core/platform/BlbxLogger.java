package com.betterlanbroadcasterx.core.platform;

/**
 * Platform-independent logging abstraction bridging SLF4J (Velocity/Paper) and JUL (Spigot/BungeeCord)
 * without coupling {@code blbx-core} to any logging framework or Minecraft API.
 */
public interface BlbxLogger {

    void info(String message);

    void warn(String message);

    void warn(String message, Throwable cause);

    void error(String message);

    void error(String message, Throwable cause);

    void debug(String message);

    /**
     * Returns a silent no-op logger useful for deterministic unit tests.
     */
    static BlbxLogger noop() {
        return NoopLogger.INSTANCE;
    }

    enum NoopLogger implements BlbxLogger {
        INSTANCE;

        @Override
        public void info(String message) {
        }

        @Override
        public void warn(String message) {
        }

        @Override
        public void warn(String message, Throwable cause) {
        }

        @Override
        public void error(String message) {
        }

        @Override
        public void error(String message, Throwable cause) {
        }

        @Override
        public void debug(String message) {
        }
    }
}
