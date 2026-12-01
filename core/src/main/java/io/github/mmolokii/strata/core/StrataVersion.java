package io.github.mmolokii.strata.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

/** The build's version and the world generator's version (ADR 0005). */
public final class StrataVersion {

    /**
     * Version of world generation output. Bump it in any change that alters what a seed generates,
     * together with the golden world hashes (ADR 0005).
     */
    public static final int GENERATOR_VERSION = 0;

    private static final String RESOURCE = "strata-version.properties";

    private StrataVersion() {}

    /** The build version from Gradle, e.g. {@code 0.1.0-SNAPSHOT}. */
    public static String version() {
        try (InputStream in = StrataVersion.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException(RESOURCE + " is missing from the classpath");
            }
            Properties properties = new Properties();
            properties.load(in);
            String version = properties.getProperty("version");
            if (version == null || version.isBlank()) {
                throw new IllegalStateException(RESOURCE + " has no version");
            }
            return version;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** One-line description for {@code --version} output and logs. */
    public static String describe() {
        return "Strata " + version() + " (generator " + GENERATOR_VERSION + ")";
    }
}
