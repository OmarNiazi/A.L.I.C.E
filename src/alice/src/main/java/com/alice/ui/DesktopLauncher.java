package com.alice.ui;

/**
 * Plain JVM entry point used by native packages.
 *
 * <p>Keeping the packaged main class separate from the JavaFX Application
 * subclass lets the bundled launcher put the JavaFX jars on its class path
 * before {@link App} is loaded.</p>
 */
public final class DesktopLauncher {

    private DesktopLauncher() {}

    public static void main(String[] args) {
        App.main(args);
    }
}
