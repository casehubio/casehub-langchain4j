package io.casehub.langchain4j.simulation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelRequestContext;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class SimulatedChatModelTest {

    static final String CONFIG = ChatSimulationTest.CONFIG;

    static ChatRequest ask(String text) {
        return ChatRequest.builder().messages(UserMessage.from(text)).build();
    }

    @Test
    void chat_answersFromCorpus() {
        ChatModel model = SimulatedChatModel.builder().config(CONFIG).build();

        assertThat(model.chat(ask("What is the balance for account acc-100?")).aiMessage().text())
                .isEqualTo("The balance for account acc-100 is £3,245.00");
    }

    @Test
    void chat_toolCallOutput() {
        ChatModel model = SimulatedChatModel.builder().config(CONFIG).build();

        ChatResponse response = model.chat(ask("Transfer £500 from acc-100 to acc-200"));

        assertThat(response.aiMessage().toolExecutionRequests()).singleElement().satisfies(r -> {
            assertThat(r.name()).isEqualTo("transfer");
            assertThat(r.arguments()).isEqualTo("{\"from\":\"acc-100\",\"to\":\"acc-200\",\"amount\":500}");
        });
    }

    @Test
    void chat_miss_namesKeyAndExtractor() {
        ChatModel model = SimulatedChatModel.builder().config(CONFIG).build();

        assertThatThrownBy(() -> model.chat(ask("What's the weather?")))
                .isInstanceOfSatisfying(ChatSimulationMissException.class, e -> {
                    assertThat(e.method()).isEqualTo("chat-model.chat");
                    assertThat(e.key()).contains("What's the weather?");
                    assertThat(e.extractor()).isEqualTo("conversation");
                    assertThat(e.getMessage()).contains("chat-model.chat").contains("conversation");
                });
    }

    @Test
    void chat_noStrategyConfigured_isMiss() {
        ChatModel model = SimulatedChatModel.builder().config("classpath:simulation/empty-simulation.yaml").build();

        assertThatThrownBy(() -> model.chat(ask("hello"))).isInstanceOf(ChatSimulationMissException.class);
    }

    @Test
    void chat_firesListeners() {
        List<String> events = new CopyOnWriteArrayList<>();
        ChatModelListener listener = new ChatModelListener() {
            @Override
            public void onRequest(ChatModelRequestContext context) {
                events.add("request");
            }

            @Override
            public void onResponse(ChatModelResponseContext context) {
                events.add("response:" + context.chatResponse().aiMessage().text());
            }
        };
        ChatModel model = SimulatedChatModel.builder().config(CONFIG).listeners(List.of(listener)).build();

        model.chat(ask("What is the balance for account acc-100?"));

        assertThat(events).containsExactly("request", "response:The balance for account acc-100 is £3,245.00");
    }

    @Test
    void streaming_emitsPartialThenComplete() {
        List<String> events = new CopyOnWriteArrayList<>();
        SimulatedStreamingChatModel model = SimulatedStreamingChatModel.builder().config(CONFIG).build();

        model.chat(ask("What is the balance for account acc-100?"), new StreamingChatResponseHandler() {
            @Override
            public void onPartialResponse(String partial) {
                events.add("partial:" + partial);
            }

            @Override
            public void onCompleteResponse(ChatResponse response) {
                events.add("complete:" + response.aiMessage().text());
            }

            @Override
            public void onError(Throwable error) {
                events.add("error");
            }
        });

        assertThat(events).containsExactly("partial:The balance for account acc-100 is £3,245.00", "complete:The balance for account acc-100 is £3,245.00");
    }

    @Test
    void streaming_miss_callsOnError() {
        AtomicReference<Throwable> error = new AtomicReference<>();
        SimulatedStreamingChatModel model = SimulatedStreamingChatModel.builder().config(CONFIG).build();

        model.chat(ask("unknown question"), new StreamingChatResponseHandler() {
            @Override
            public void onCompleteResponse(ChatResponse response) {}

            @Override
            public void onError(Throwable e) {
                error.set(e);
            }
        });

        assertThat(error.get()).isInstanceOf(ChatSimulationMissException.class);
    }

    @Test
    void builder_requiresConfigOrSimulation() {
        assertThatThrownBy(() -> SimulatedChatModel.builder().build()).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> SimulatedStreamingChatModel.builder().build()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void builder_withSimulation_sharesIt() {
        ChatSimulation simulation = ChatSimulation.load(CONFIG, ChatKeys.conversation());
        ChatModel model = SimulatedChatModel.builder().simulation(simulation).build();

        assertThat(model.chat(ask("What is the balance for account acc-100?")).aiMessage().text()).isEqualTo("The balance for account acc-100 is £3,245.00");
    }
}
