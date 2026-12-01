package io.casehub.langchain4j.simulation;

import com.fasterxml.jackson.core.JsonProcessingException;
import io.casehub.langchain4j.simulation.ChatSimulationInput.Message;
import io.casehub.langchain4j.simulation.ChatSimulationInput.ToolCall;
import io.casehub.platform.simulation.KeyExtractor;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Corpus keys for {@value ChatSimulation#METHOD}. Extractors accept a {@link ChatSimulationInput} or
 * its corpus map and give both the same key.
 *
 * <p>{@link #conversation()} — the canonical input (compact JSON, keys sorted, tool-call arguments
 * re-serialised compactly), normalised. {@link #lastUserMessage()} — {@code user:} followed by the
 * normalised text of the last user message. Normalisation replaces UUIDs with {@code <UUID>} and
 * ISO-8601 timestamps (optional fraction, optional {@code Z} or offset) with {@code <TIMESTAMP>}.
 */
public final class ChatKeys {

    static final String CONVERSATION = "conversation";
    static final String LAST_USER_MESSAGE = "last-user-message";

    private static final Pattern UUID =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern TIMESTAMP =
            Pattern.compile("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?(Z|[+-]\\d{2}:?\\d{2})?");

    private ChatKeys() {}

    /** The whole conversation: every message, its tool calls and results, and the tools offered. */
    public static KeyExtractor<Object> conversation() {
        return new Named(CONVERSATION, input -> normalise(canonical(input)));
    }

    /** The last user message only — for hand-written corpora that leave out the history. */
    public static KeyExtractor<Object> lastUserMessage() {
        return new Named(LAST_USER_MESSAGE, input -> {
            List<Message> messages = input.messages();
            for (int i = messages.size() - 1; i >= 0; i--) {
                if ("USER".equals(messages.get(i).role())) {
                    String text = messages.get(i).text();
                    return "user:" + normalise(text == null ? "" : text);
                }
            }
            throw new IllegalArgumentException("The request has no user message to key on");
        });
    }

    /** {@code conversation} or {@code last-user-message}. */
    public static KeyExtractor<Object> named(String name) {
        return switch (name == null ? "" : name) {
            case CONVERSATION -> conversation();
            case LAST_USER_MESSAGE -> lastUserMessage();
            default -> throw new IllegalArgumentException(
                    "Unknown simulation key '" + name + "' — use " + CONVERSATION + " or " + LAST_USER_MESSAGE);
        };
    }

    /** Replaces UUIDs and ISO-8601 timestamps with placeholders. */
    public static String normalise(String text) {
        String withoutIds = UUID.matcher(text).replaceAll("<UUID>");
        return TIMESTAMP.matcher(withoutIds).replaceAll("<TIMESTAMP>");
    }

    private static String canonical(ChatSimulationInput input) {
        List<Message> messages = input.messages().stream()
                .map(m -> new Message(m.role(), m.text(), canonicalCalls(m.toolCalls()), m.toolCallId(), m.toolName()))
                .toList();
        try {
            return Json.MAPPER.writeValueAsString(ChatSimulationCodec.toMap(new ChatSimulationInput(messages, input.tools())));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot write the simulation key", e);
        }
    }

    private static List<ToolCall> canonicalCalls(List<ToolCall> calls) {
        return calls == null
                ? null
                : calls.stream().map(c -> new ToolCall(c.id(), c.name(), Json.canonical(c.arguments()))).toList();
    }

    private record Named(String name, java.util.function.Function<ChatSimulationInput, String> key)
            implements KeyExtractor<Object> {

        @Override
        public String extract(Object input) {
            ChatSimulationInput typed = switch (input) {
                case ChatSimulationInput i -> i;
                case Map<?, ?> m -> ChatSimulationCodec.inputFromMap(m);
                default -> throw new IllegalArgumentException(
                        "Simulation keys need a ChatSimulationInput or its corpus map, not " + input);
            };
            return key.apply(typed);
        }

        @Override
        public String toString() {
            return name;
        }
    }
}
