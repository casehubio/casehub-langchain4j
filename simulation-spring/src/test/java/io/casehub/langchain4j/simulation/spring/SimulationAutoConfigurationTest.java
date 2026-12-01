package io.casehub.langchain4j.simulation.spring;

import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import io.casehub.langchain4j.simulation.CapturingChatModelListener;
import io.casehub.langchain4j.simulation.ChatSimulation;
import io.casehub.langchain4j.simulation.SimulatedChatModel;
import io.casehub.langchain4j.simulation.SimulatedStreamingChatModel;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class SimulationAutoConfigurationTest {

    static final String REPLAY_CONFIG = "casehub.langchain4j.simulation.config=classpath:simulation/test-simulation.yaml";

    static final ChatModelListener APP_LISTENER = new ChatModelListener() {};

    /** The application's "real" model, built with a listener the way the LangChain4j starters do. */
    static ChatModel appModel() {
        return new ChatModel() {
            @Override
            public ChatResponse doChat(ChatRequest request) {
                return ChatResponse.builder().aiMessage(AiMessage.from("real")).build();
            }

            @Override
            public List<ChatModelListener> listeners() {
                return List.of(APP_LISTENER);
            }
        };
    }

    static StreamingChatModel appStreamingModel() {
        return new StreamingChatModel() {
            @Override
            public void doChat(ChatRequest request, StreamingChatResponseHandler handler) {
                handler.onCompleteResponse(ChatResponse.builder().aiMessage(AiMessage.from("real")).build());
            }
        };
    }

    final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SimulationAutoConfiguration.class))
            .withBean("appModel", ChatModel.class, SimulationAutoConfigurationTest::appModel)
            .withBean("appStreamingModel", StreamingChatModel.class, SimulationAutoConfigurationTest::appStreamingModel);

    static ChatRequest ask(String text) {
        return ChatRequest.builder().messages(UserMessage.from(text)).build();
    }

    @Test
    void replay_replacesChatModelBeans_keepsListeners() {
        runner.withPropertyValues("casehub.langchain4j.simulation.mode=replay", REPLAY_CONFIG).run(context -> {
            ChatModel model = context.getBean("appModel", ChatModel.class);

            assertThat(model).isInstanceOf(SimulatedChatModel.class);
            assertThat(model.listeners()).containsExactly(APP_LISTENER);
            assertThat(model.chat(ask("What is the balance for account acc-100?")).aiMessage().text())
                    .isEqualTo("The balance for account acc-100 is £3,245.00");
            assertThat(context).hasSingleBean(ChatSimulation.class);
        });
    }

    @Test
    void replay_replacesStreamingChatModelBeans() {
        runner.withPropertyValues("casehub.langchain4j.simulation.mode=replay", REPLAY_CONFIG).run(context ->
                assertThat(context.getBean("appStreamingModel", StreamingChatModel.class))
                        .isInstanceOf(SimulatedStreamingChatModel.class));
    }

    @Test
    void capture_registersListener(@TempDir Path dir) {
        runner.withPropertyValues("casehub.langchain4j.simulation.mode=capture",
                        "casehub.langchain4j.simulation.capture-file=" + dir.resolve("captured.yaml"))
                .run(context -> {
                    assertThat(context).hasSingleBean(CapturingChatModelListener.class);
                    assertThat(context.getBean("appModel", ChatModel.class)).isNotInstanceOf(SimulatedChatModel.class);
                });
    }

    @Test
    void off_registersNothing() {
        runner.run(context -> {
            assertThat(context).doesNotHaveBean(ChatSimulation.class);
            assertThat(context).doesNotHaveBean(CapturingChatModelListener.class);
            assertThat(context.getBean("appModel", ChatModel.class).chat(ask("x")).aiMessage().text()).isEqualTo("real");
        });
    }

    @Test
    void replayWithoutConfig_failsContext() {
        runner.withPropertyValues("casehub.langchain4j.simulation.mode=replay").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .hasMessageContaining("casehub.langchain4j.simulation.config");
        });
    }

    @Test
    void replay_keyProperty_selectsExtractor() {
        runner.withPropertyValues("casehub.langchain4j.simulation.mode=replay", REPLAY_CONFIG,
                        "casehub.langchain4j.simulation.key=last-user-message")
                .run(context -> assertThat(context.getBean(ChatSimulation.class).keys().toString())
                        .isEqualTo("last-user-message"));
    }
}
