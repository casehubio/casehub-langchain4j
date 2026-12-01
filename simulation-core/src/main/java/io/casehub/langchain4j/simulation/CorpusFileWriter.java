package io.casehub.langchain4j.simulation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLGenerator;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Writes {@value ChatSimulation#METHOD} records into a corpus file in platform's corpus-file format
 * ({@code chat-model.chat: [ {key, input, output}, … ]}). Records already in the file are kept; a key
 * already present is not written again. Every append rewrites the whole file through a temporary file
 * and an atomic move, so the file is always complete YAML.
 */
public final class CorpusFileWriter {

    private static final ObjectMapper YAML = new ObjectMapper(
            new YAMLFactory().disable(YAMLGenerator.Feature.WRITE_DOC_START_MARKER)
                    .enable(YAMLGenerator.Feature.MINIMIZE_QUOTES));

    private final Path file;
    private final Map<String, Object> root;
    private final List<Object> records;
    private final Set<String> keys = new HashSet<>();

    /** Reads the records already in {@code file}; a missing file starts empty. */
    @SuppressWarnings("unchecked")
    public CorpusFileWriter(Path file) {
        this.file = file.toAbsolutePath();
        Map<String, Object> existing = new LinkedHashMap<>();
        if (Files.exists(this.file)) {
            try {
                Object parsed = YAML.readValue(this.file.toFile(), Object.class);
                if (parsed instanceof Map<?, ?> map) {
                    existing = (Map<String, Object>) map;
                } else if (parsed != null) {
                    throw new IllegalStateException("Capture file " + this.file + " is not a corpus map");
                }
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read capture file " + this.file + ": " + e.getMessage(), e);
            }
        }
        this.root = new LinkedHashMap<>(existing);
        Object method = root.get(ChatSimulation.METHOD);
        this.records = method instanceof List<?> list ? new ArrayList<>(list) : new ArrayList<>();
        root.put(ChatSimulation.METHOD, records);
        for (Object record : records) {
            if (record instanceof Map<?, ?> map && map.get("key") != null) {
                keys.add(map.get("key").toString());
            }
        }
    }

    /** Appends a record; {@code false} when its key is already in the file. */
    public synchronized boolean append(String key, Map<String, Object> input, Map<String, Object> output) {
        if (!keys.add(key)) {
            return false;
        }
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("key", key);
        record.put("input", input);
        record.put("output", output);
        records.add(record);
        try {
            write();
        } catch (IOException e) {
            records.remove(records.size() - 1);
            keys.remove(key);
            throw new UncheckedIOException("Cannot write capture file " + file, e);
        }
        return true;
    }

    public Path file() {
        return file;
    }

    private void write() throws IOException {
        Path dir = file.getParent();
        if (dir != null) {
            Files.createDirectories(dir);
        }
        Path temp = Files.createTempFile(dir, file.getFileName().toString(), ".tmp");
        try {
            YAML.writeValue(temp.toFile(), root);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
