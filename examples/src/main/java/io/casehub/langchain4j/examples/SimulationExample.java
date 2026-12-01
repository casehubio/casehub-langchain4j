package io.casehub.langchain4j.examples;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import io.casehub.langchain4j.simulation.CapturingChatModelListener;
import io.casehub.langchain4j.simulation.ChatKeys;
import io.casehub.langchain4j.simulation.SimulatedChatModel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Agent simulation: capture a model's answers once, replay them offline in tests.
 *
 * <p>In an application the mode property does the wiring ({@code casehub.langchain4j.simulation.mode}
 * = {@code capture} during development, {@code replay} in CI). This example does both steps by hand:
 * the "real" model is an offline stand-in.
 */
public final class SimulationExample {

    private SimulationExample() {}

    /** Asks the same question twice: first against the captured real model, then against the replay. */
    public static List<String> captureThenReplay(Path dir) throws IOException {
        Path captured = dir.resolve("captured.yaml");
        String question = "What is the balance for account acc-100?";

        // 1. Development: the real model runs; the listener writes each exchange to the corpus file.
        ChatModel real = new BankModel(CapturingChatModelListener.toFile(captured.toString(), ChatKeys.conversation()));
        String live = real.chat(question);

        // 2. CI: a simulation.yaml points at the captured file; the simulated model answers from it.
        Path config = dir.resolve("simulation.yaml");
        Files.writeString(config, """
                methods:
                  chat-model.chat:
                    strategy: key
                    corpus-files:
                      - %s
                """.formatted(captured));
        ChatModel replay = SimulatedChatModel.builder().config(config.toString()).build();
        return List.of(live, replay.chat(question));
    }

    /** Stands in for a real provider model; answers offline. */
    static final class BankModel implements ChatModel {

        private final ChatModelListener listener;

        BankModel(ChatModelListener listener) {
            this.listener = listener;
        }

        @Override
        public List<ChatModelListener> listeners() {
            return List.of(listener);
        }

        @Override
        public ChatResponse doChat(ChatRequest request) {
            return ChatResponse.builder()
                    .aiMessage(AiMessage.from("The balance for account acc-100 is £3,245.00"))
                    .build();
        }
    }
}
