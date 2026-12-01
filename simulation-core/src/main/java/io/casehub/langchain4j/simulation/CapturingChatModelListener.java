package io.casehub.langchain4j.simulation;

import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import io.casehub.platform.simulation.KeyExtractor;
import java.util.Objects;
import org.jboss.logging.Logger;

/**
 * Records every successful exchange of the models it is attached to into a capture file that replay
 * reads unchanged ({@link CorpusFileWriter}). Capture never fails or changes a call: a problem is
 * logged at WARN.
 */
public class CapturingChatModelListener implements ChatModelListener {

    private static final Logger LOG = Logger.getLogger(CapturingChatModelListener.class);

    private final CorpusFileWriter writer;
    private final KeyExtractor<Object> keys;

    public CapturingChatModelListener(CorpusFileWriter writer, KeyExtractor<Object> keys) {
        this.writer = Objects.requireNonNull(writer, "writer");
        this.keys = Objects.requireNonNull(keys, "keys");
    }

    /** Captures into a file location ({@code file:} or a plain path; {@code classpath:} is rejected). */
    public static CapturingChatModelListener toFile(String location, KeyExtractor<Object> keys) {
        return new CapturingChatModelListener(new CorpusFileWriter(SimulationPaths.path(location)), keys);
    }

    @Override
    public void onResponse(ChatModelResponseContext context) {
        try {
            ChatSimulationInput input = ChatSimulationCodec.input(context.chatRequest());
            ChatSimulationOutput output = ChatSimulationCodec.output(context.chatResponse());
            writer.append(keys.extract(input), ChatSimulationCodec.toMap(input), ChatSimulationCodec.toMap(output));
        } catch (RuntimeException e) {
            LOG.warnf(e, "Agent simulation capture failed — the exchange is not recorded in %s", writer.file());
        }
    }

    public CorpusFileWriter writer() {
        return writer;
    }
}
