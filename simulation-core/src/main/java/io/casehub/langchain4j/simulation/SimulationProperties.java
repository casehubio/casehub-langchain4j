package io.casehub.langchain4j.simulation;

/** Configuration property names of the agent simulation module. */
public final class SimulationProperties {

    /** {@code off} (default), {@code replay} or {@code capture}; a build-time property in Quarkus, a runtime property in Spring Boot. */
    public static final String MODE = "casehub.langchain4j.simulation.mode";

    /** The platform {@code simulation.yaml} replay answers from. */
    public static final String CONFIG = "casehub.langchain4j.simulation.config";

    /** The corpus file capture writes. */
    public static final String CAPTURE_FILE = "casehub.langchain4j.simulation.capture-file";

    /** {@code conversation} (default) or {@code last-user-message}. */
    public static final String KEY = "casehub.langchain4j.simulation.key";

    private SimulationProperties() {}
}
