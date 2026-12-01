package io.casehub.langchain4j.simulation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLGenerator;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Writes {@value ChatSimulation#METHOD} records into a corpus file in platform's corpus-file format
 * ({@code chat-model.chat: [ {key, input, output}, … ]}). Records already in the file are kept; a key
 * already present is not written again.
 *
 * <p>Every append re-reads the file and rewrites it through a temporary file and an atomic move, under
 * a lock shared by every writer of the same file in this JVM and a file lock ({@code <file>.lock})
 * across JVMs — so several writers of one file (cached Spring test contexts, parallel forks) never lose
 * each other's records, and the file is always complete YAML.
 */
public final class CorpusFileWriter {

    private static final ObjectMapper YAML = new ObjectMapper(
            new YAMLFactory().disable(YAMLGenerator.Feature.WRITE_DOC_START_MARKER)
                    .enable(YAMLGenerator.Feature.MINIMIZE_QUOTES));

    private static final Map<Path, Object> MONITORS = new ConcurrentHashMap<>();

    private final Path file;
    private final Path lockFile;
    private final Object monitor;

    /** Checks that an existing {@code file} is a readable corpus; a missing file is fine. */
    public CorpusFileWriter(Path file) {
        this.file = file.toAbsolutePath().normalize();
        this.lockFile = this.file.resolveSibling(this.file.getFileName() + ".lock");
        this.monitor = MONITORS.computeIfAbsent(this.file, f -> new Object());
        read();
    }

    /** Appends a record; {@code false} when its key is already in the file. */
    public boolean append(String key, Map<String, Object> input, Map<String, Object> output) {
        synchronized (monitor) {
            try {
                Path dir = file.getParent();
                if (dir != null) {
                    Files.createDirectories(dir);
                }
                try (FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                        FileLock ignored = channel.lock()) {
                    Map<String, Object> root = read();
                    List<Object> records = records(root);
                    for (Object record : records) {
                        if (record instanceof Map<?, ?> map && key.equals(String.valueOf(map.get("key")))) {
                            return false;
                        }
                    }
                    Map<String, Object> record = new LinkedHashMap<>();
                    record.put("key", key);
                    record.put("input", input);
                    record.put("output", output);
                    records.add(record);
                    root.put(ChatSimulation.METHOD, records);
                    write(root);
                    return true;
                }
            } catch (IOException e) {
                throw new UncheckedIOException("Cannot write capture file " + file, e);
            }
        }
    }

    public Path file() {
        return file;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> read() {
        if (!Files.exists(file)) {
            return new LinkedHashMap<>();
        }
        try {
            Object parsed = YAML.readValue(file.toFile(), Object.class);
            if (parsed == null) {
                return new LinkedHashMap<>();
            }
            if (!(parsed instanceof Map<?, ?> map)) {
                throw new IllegalStateException("Capture file " + file + " is not a corpus map");
            }
            return new LinkedHashMap<>((Map<String, Object>) map);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read capture file " + file + ": " + e.getMessage(), e);
        }
    }

    private static List<Object> records(Map<String, Object> root) {
        Object method = root.get(ChatSimulation.METHOD);
        return method instanceof List<?> list ? new ArrayList<>(list) : new ArrayList<>();
    }

    private void write(Map<String, Object> root) throws IOException {
        Path temp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
        try {
            YAML.writeValue(temp.toFile(), root);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
