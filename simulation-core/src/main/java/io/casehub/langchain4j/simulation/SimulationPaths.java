package io.casehub.langchain4j.simulation;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

/** Opens this module's configured locations: {@code classpath:}, {@code file:} or a plain path. */
public final class SimulationPaths {

    static final String CLASSPATH = "classpath:";
    static final String FILE = "file:";

    private SimulationPaths() {}

    /** The location as a stream; a missing location fails naming it. */
    public static InputStream open(String location) {
        if (location == null || location.isBlank()) {
            throw new IllegalArgumentException("No simulation location given");
        }
        if (location.startsWith(CLASSPATH)) {
            String resource = location.substring(CLASSPATH.length());
            InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(resource);
            if (in == null) {
                throw new IllegalArgumentException("Simulation resource not found on the classpath: " + resource);
            }
            return in;
        }
        Path path = path(location);
        try {
            return Files.newInputStream(path);
        } catch (NoSuchFileException e) {
            throw new IllegalArgumentException("Simulation file not found: " + path, e);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read simulation file " + path, e);
        }
    }

    /** A file location as a path ({@code file:} stripped); {@code classpath:} is rejected. */
    public static Path path(String location) {
        if (location.startsWith(CLASSPATH)) {
            throw new IllegalArgumentException("A file location is needed, not a classpath resource: " + location);
        }
        return Path.of(location.startsWith(FILE) ? location.substring(FILE.length()) : location);
    }
}
