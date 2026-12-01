package io.casehub.langchain4j.simulation;

import io.casehub.platform.simulation.InvocationRecord;
import io.casehub.platform.simulation.KeyExtractor;
import io.casehub.platform.simulation.SimulationConfig;
import io.casehub.platform.simulation.SimulationCorpus;
import io.casehub.platform.simulation.SimulationOverlay;
import io.casehub.platform.simulation.SimulationProfile;
import io.casehub.platform.simulation.SimulationRuntime;
import io.casehub.platform.simulation.config.YamlSimulationConfig;
import io.casehub.platform.simulation.inmem.InMemorySimulationCorpus;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A platform {@link SimulationRuntime} for {@value #METHOD} whose corpus records all carry keys.
 *
 * <p>Platform matches corpus records on their stored key only, and its YAML loader leaves the key
 * {@code null} when an entry has none. This class computes those keys with the active extractor —
 * for the base corpus and for every profile or overlay pushed through it — and registers the
 * extractor on the runtime. Overlays pushed on {@link #runtime()} directly must carry explicit keys.
 */
public final class ChatSimulation {

    /** The corpus method for LangChain4j chat model calls. */
    public static final String METHOD = "chat-model.chat";

    private final SimulationRuntime runtime;
    private final KeyExtractor<Object> keys;
    private final YamlSimulationConfig config;

    private ChatSimulation(SimulationRuntime runtime, KeyExtractor<Object> keys, YamlSimulationConfig config) {
        this.runtime = runtime;
        this.keys = keys;
        this.config = config;
        runtime.registerExtractor(METHOD, keys);
    }

    /** Loads a platform {@code simulation.yaml} ({@code classpath:}, {@code file:} or a plain path). */
    public static ChatSimulation load(String configLocation, KeyExtractor<Object> keys) {
        Objects.requireNonNull(keys, "keys");
        YamlSimulationConfig config;
        try (InputStream in = SimulationPaths.open(configLocation)) {
            config = new YamlSimulationConfig(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read simulation config " + configLocation, e);
        }
        InMemorySimulationCorpus<Object, Object> corpus = new InMemorySimulationCorpus<>();
        for (Map.Entry<String, List<InvocationRecord<Object, Object>>> entry : config.loadAllCorpus().entrySet()) {
            List<InvocationRecord<Object, Object>> records = entry.getValue();
            corpus.seed(entry.getKey(), METHOD.equals(entry.getKey()) ? keyed(records, keys) : records);
        }
        return new ChatSimulation(new SimulationRuntime(config, corpus), keys, config);
    }

    /** Wraps a runtime the caller built; its {@value #METHOD} records must carry keys. */
    public static ChatSimulation of(SimulationRuntime runtime, KeyExtractor<Object> keys) {
        return new ChatSimulation(Objects.requireNonNull(runtime, "runtime"), Objects.requireNonNull(keys, "keys"), null);
    }

    public SimulationRuntime runtime() {
        return runtime;
    }

    public KeyExtractor<Object> keys() {
        return keys;
    }

    /** Pushes a profile of the loaded config as an overlay, its records keyed. */
    public SimulationOverlay pushProfile(String name) {
        SimulationProfile profile = config == null ? null : config.resolve(name).orElse(null);
        if (profile == null) {
            throw new IllegalArgumentException("Unknown simulation profile '" + name + "'"
                    + (config == null ? " — this simulation was not loaded from a config" : ""));
        }
        @SuppressWarnings("unchecked")
        SimulationCorpus<Object, Object> corpus = (SimulationCorpus<Object, Object>) profile.corpus();
        return pushOverlay(profile.config(), corpus);
    }

    /** Pushes an overlay whose {@value #METHOD} records are keyed first. */
    public SimulationOverlay pushOverlay(SimulationConfig overlayConfig, SimulationCorpus<Object, Object> corpus) {
        InMemorySimulationCorpus<Object, Object> keyedCorpus = new InMemorySimulationCorpus<>();
        keyedCorpus.seed(METHOD, keyed(corpus.list(METHOD), keys));
        return runtime.pushOverlay(overlayConfig, keyedCorpus);
    }

    public void popOverlay(SimulationOverlay overlay) {
        runtime.popOverlay(overlay);
    }

    public void popAll() {
        runtime.popAll();
    }

    private static List<InvocationRecord<Object, Object>> keyed(
            List<InvocationRecord<Object, Object>> records, KeyExtractor<Object> keys) {
        return records.stream()
                .map(r -> r.key() != null
                        ? r
                        : new InvocationRecord<>(r.tenancyId(), keys.extract(r.input()), r.input(), r.output(), r.recordedAt()))
                .toList();
    }
}
