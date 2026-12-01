package io.casehub.langchain4j.simulation;

/** The corpus has no answer for a request. Replay never falls back to a real model. */
public class ChatSimulationMissException extends RuntimeException {

    private final String method;
    private final String key;
    private final String extractor;

    public ChatSimulationMissException(String method, String key, String extractor, Throwable cause) {
        super("No simulated answer for " + method + " (key extractor '" + extractor + "'): " + key
                + " — add a corpus entry with this input, or capture it", cause);
        this.method = method;
        this.key = key;
        this.extractor = extractor;
    }

    public String method() {
        return method;
    }

    public String key() {
        return key;
    }

    public String extractor() {
        return extractor;
    }
}
