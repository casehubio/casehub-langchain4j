package io.casehub.langchain4j.simulation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.casehub.langchain4j.simulation.ChatSimulationInput.Message;
import io.casehub.langchain4j.simulation.ChatSimulationInput.ToolCall;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ChatKeysTest {

    static ChatSimulationInput conversation(String... texts) {
        List<Message> messages = new java.util.ArrayList<>();
        messages.add(new Message("SYSTEM", "You are a banking assistant.", null, null, null));
        for (int i = 0; i < texts.length; i++) {
            messages.add(new Message(i % 2 == 0 ? "USER" : "AI", texts[i], null, null, null));
        }
        return new ChatSimulationInput(messages, List.of("getBalance"));
    }

    @Test
    void typedAndMap_sameKey() {
        ChatSimulationInput input = ChatSimulationCodec.input(ChatSimulationCodecTest.fullRequest());

        assertThat(ChatKeys.conversation().extract(ChatSimulationCodec.toMap(input)))
                .isEqualTo(ChatKeys.conversation().extract(input));
    }

    @Test
    void argumentsAsMap_sameKeyAsString() {
        Map<String, Object> asString = toolCallInput("{\"account\": \"acc-100\", \"currency\": \"GBP\"}");
        Map<String, Object> asMap = toolCallInput(Map.of("currency", "GBP", "account", "acc-100"));

        assertThat(ChatKeys.conversation().extract(asMap)).isEqualTo(ChatKeys.conversation().extract(asString));
    }

    private static Map<String, Object> toolCallInput(Object arguments) {
        Map<String, Object> call = new LinkedHashMap<>();
        call.put("id", "call-1");
        call.put("name", "getBalance");
        call.put("arguments", arguments);
        Map<String, Object> ai = new LinkedHashMap<>();
        ai.put("role", "AI");
        ai.put("toolCalls", List.of(call));
        return Map.of("messages", List.of(Map.of("role", "USER", "text", "balance?"), ai));
    }

    @Test
    void differentHistory_differentKey() {
        ChatSimulationInput first = conversation("hello", "hi there", "transfer £500");
        ChatSimulationInput second = conversation("good morning", "morning", "transfer £500");

        assertThat(ChatKeys.conversation().extract(first)).isNotEqualTo(ChatKeys.conversation().extract(second));
        assertThat(ChatKeys.lastUserMessage().extract(first)).isEqualTo(ChatKeys.lastUserMessage().extract(second));
    }

    @Test
    void uuidAndTimestamps_normalised() {
        String a = ChatKeys.conversation().extract(
                conversation("case 3f2b8a52-1c4e-4f7a-9d0e-6b2a1c3d4e5f at 2026-12-01T10:15:30Z, due 2026-12-02T08:00:00.123+02:00"));
        String b = ChatKeys.conversation().extract(
                conversation("case 9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d at 2027-01-15T23:59:59Z, due 2027-01-16T00:00:00.999-05:00"));

        assertThat(a).isEqualTo(b);
    }

    @Test
    void named_rejectsUnknown() {
        assertThat(ChatKeys.named("conversation").toString()).isEqualTo("conversation");
        assertThat(ChatKeys.named("last-user-message").toString()).isEqualTo("last-user-message");
        assertThatThrownBy(() -> ChatKeys.named("x"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("conversation")
                .hasMessageContaining("last-user-message");
    }

    @Test
    void lastUserMessage_noUserMessage() {
        ChatSimulationInput input =
                new ChatSimulationInput(List.of(new Message("SYSTEM", "sys", null, null, null)), null);

        assertThatThrownBy(() -> ChatKeys.lastUserMessage().extract(input))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void toolCallArgumentWhitespace_ignored() {
        ChatSimulationInput compact = new ChatSimulationInput(List.of(new Message("AI", null,
                List.of(new ToolCall("c", "t", "{\"a\":1}")), null, null)), null);
        ChatSimulationInput spaced = new ChatSimulationInput(List.of(new Message("AI", null,
                List.of(new ToolCall("c", "t", "{ \"a\" : 1 }")), null, null)), null);

        assertThat(ChatKeys.conversation().extract(compact)).isEqualTo(ChatKeys.conversation().extract(spaced));
    }
}
