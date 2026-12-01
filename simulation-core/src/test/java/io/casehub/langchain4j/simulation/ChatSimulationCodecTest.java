package io.casehub.langchain4j.simulation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import io.casehub.langchain4j.simulation.ChatSimulationInput.Message;
import io.casehub.langchain4j.simulation.ChatSimulationInput.ToolCall;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ChatSimulationCodecTest {

    static final String ARGS = "{\"account\":\"acc-100\"}";

    static ChatRequest fullRequest() {
        return ChatRequest.builder()
                .messages(
                        SystemMessage.from("sys"),
                        UserMessage.from("hi"),
                        AiMessage.from(ToolExecutionRequest.builder().id("call-1").name("getBalance").arguments(ARGS).build()),
                        ToolExecutionResultMessage.from("call-1", "getBalance", "3245.00"))
                .toolSpecifications(
                        ToolSpecification.builder().name("getBalance").build(),
                        ToolSpecification.builder().name("transfer").build())
                .build();
    }

    @Test
    void request_mapsAllMessageKinds() {
        ChatSimulationInput input = ChatSimulationCodec.input(fullRequest());

        assertThat(input.messages()).extracting(Message::role).containsExactly("SYSTEM", "USER", "AI", "TOOL");
        assertThat(input.messages().get(0).text()).isEqualTo("sys");
        assertThat(input.messages().get(1).text()).isEqualTo("hi");
        assertThat(input.messages().get(2).toolCalls()).containsExactly(new ToolCall("call-1", "getBalance", ARGS));
        Message tool = input.messages().get(3);
        assertThat(tool.toolCallId()).isEqualTo("call-1");
        assertThat(tool.toolName()).isEqualTo("getBalance");
        assertThat(tool.text()).isEqualTo("3245.00");
        assertThat(input.tools()).containsExactly("getBalance", "transfer");
    }

    @Test
    void inputMap_roundTrips() {
        ChatSimulationInput input = ChatSimulationCodec.input(fullRequest());

        Map<String, Object> map = ChatSimulationCodec.toMap(input);

        assertThat(ChatSimulationCodec.inputFromMap(map)).isEqualTo(input);
        @SuppressWarnings("unchecked")
        Map<String, Object> user = ((List<Map<String, Object>>) map.get("messages")).get(1);
        assertThat(user).containsOnlyKeys("role", "text");
    }

    @Test
    void output_roundTripsThroughResponse() {
        ChatSimulationOutput full =
                new ChatSimulationOutput("x", List.of(new ToolCall("call-2", "transfer", "{}")), "STOP", 42, 12);
        ChatSimulationOutput textOnly = new ChatSimulationOutput("only text", null, null, null, null);

        assertThat(ChatSimulationCodec.output(ChatSimulationCodec.response(full))).isEqualTo(full);
        assertThat(ChatSimulationCodec.output(ChatSimulationCodec.response(textOnly))).isEqualTo(textOnly);
        assertThat(ChatSimulationCodec.outputFromMap(ChatSimulationCodec.toMap(full))).isEqualTo(full);
    }

    @Test
    void roleCase_normalised() {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "user");
        message.put("text", "hi");

        ChatSimulationInput input = ChatSimulationCodec.inputFromMap(Map.of("messages", List.of(message)));

        assertThat(input.messages().get(0).role()).isEqualTo("USER");
    }

    @Test
    void imageContent_rejectedWithContentType() {
        ChatRequest request = ChatRequest.builder()
                .messages(UserMessage.from(TextContent.from("look"), ImageContent.from("https://example.com/a.png")))
                .build();

        assertThatThrownBy(() -> ChatSimulationCodec.input(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("IMAGE");
    }

    @Test
    void response_hasNoUsageWhenOutputHasNone() {
        ChatResponse response = ChatSimulationCodec.response(new ChatSimulationOutput("t", null, null, null, null));
        assertThat(response.aiMessage().text()).isEqualTo("t");
        assertThat(response.tokenUsage()).isNull();
    }
}
