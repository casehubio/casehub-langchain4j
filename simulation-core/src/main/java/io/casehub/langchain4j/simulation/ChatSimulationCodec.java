package io.casehub.langchain4j.simulation;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.Content;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.model.output.TokenUsage;
import io.casehub.langchain4j.simulation.ChatSimulationInput.Message;
import io.casehub.langchain4j.simulation.ChatSimulationInput.ToolCall;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Converts between LangChain4j requests and responses and the corpus form: typed records, and the
 * canonical maps the YAML corpus holds (roles upper-case, tool-call {@code arguments} a JSON string,
 * absent fields omitted).
 */
public final class ChatSimulationCodec {

    private ChatSimulationCodec() {}

    /** The corpus input for a request. Only text content is supported. */
    public static ChatSimulationInput input(ChatRequest request) {
        List<Message> messages = new ArrayList<>();
        for (ChatMessage message : request.messages()) {
            messages.add(message(message));
        }
        List<ToolSpecification> specs = request.toolSpecifications();
        List<String> tools = specs == null ? null : specs.stream().map(ToolSpecification::name).toList();
        return new ChatSimulationInput(messages, tools);
    }

    private static Message message(ChatMessage message) {
        return switch (message) {
            case SystemMessage system -> new Message("SYSTEM", system.text(), null, null, null);
            case UserMessage user -> new Message("USER", userText(user), null, null, null);
            case AiMessage ai -> new Message("AI", ai.text(), toolCalls(ai.toolExecutionRequests()), null, null);
            case ToolExecutionResultMessage tool ->
                    new Message("TOOL", tool.text(), null, tool.id(), tool.toolName());
            default -> throw new IllegalArgumentException(
                    "Agent simulation supports system, user, AI and tool messages, not " + message.type());
        };
    }

    private static String userText(UserMessage user) {
        StringBuilder text = new StringBuilder();
        for (Content content : user.contents()) {
            if (!(content instanceof TextContent part)) {
                throw new IllegalArgumentException(
                        "Agent simulation supports text content only, not " + content.type());
            }
            text.append(part.text());
        }
        return text.toString();
    }

    private static List<ToolCall> toolCalls(List<ToolExecutionRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            return null;
        }
        return requests.stream().map(r -> new ToolCall(r.id(), r.name(), r.arguments())).toList();
    }

    /** The corpus output for a response. */
    public static ChatSimulationOutput output(ChatResponse response) {
        AiMessage ai = response.aiMessage();
        TokenUsage usage = response.tokenUsage();
        FinishReason reason = response.finishReason();
        return new ChatSimulationOutput(
                ai.text(),
                toolCalls(ai.toolExecutionRequests()),
                reason == null ? null : reason.name(),
                usage == null ? null : usage.inputTokenCount(),
                usage == null ? null : usage.outputTokenCount());
    }

    /** The response a corpus output stands for. */
    public static ChatResponse response(ChatSimulationOutput output) {
        List<ToolExecutionRequest> requests = output.toolCalls() == null
                ? List.of()
                : output.toolCalls().stream()
                        .map(c -> ToolExecutionRequest.builder().id(c.id()).name(c.name()).arguments(c.arguments()).build())
                        .toList();
        AiMessage ai = requests.isEmpty() ? AiMessage.from(output.text()) : AiMessage.from(output.text(), requests);
        ChatResponse.Builder builder = ChatResponse.builder().aiMessage(ai);
        if (output.finishReason() != null) {
            builder.finishReason(finishReason(output.finishReason()));
        }
        if (output.inputTokens() != null || output.outputTokens() != null) {
            builder.tokenUsage(new TokenUsage(output.inputTokens(), output.outputTokens()));
        }
        return builder.build();
    }

    private static FinishReason finishReason(String name) {
        try {
            return FinishReason.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return FinishReason.OTHER;
        }
    }

    /** The canonical map of an input. */
    public static Map<String, Object> toMap(ChatSimulationInput input) {
        Map<String, Object> map = new LinkedHashMap<>();
        List<Map<String, Object>> messages = new ArrayList<>();
        for (Message m : input.messages()) {
            Map<String, Object> message = new LinkedHashMap<>();
            message.put("role", m.role());
            put(message, "text", m.text());
            if (m.toolCalls() != null) {
                message.put("toolCalls", toolCallMaps(m.toolCalls()));
            }
            put(message, "toolCallId", m.toolCallId());
            put(message, "toolName", m.toolName());
            messages.add(message);
        }
        map.put("messages", messages);
        if (input.tools() != null) {
            map.put("tools", input.tools());
        }
        return map;
    }

    /** The canonical map of an output. */
    public static Map<String, Object> toMap(ChatSimulationOutput output) {
        Map<String, Object> map = new LinkedHashMap<>();
        put(map, "text", output.text());
        if (output.toolCalls() != null) {
            map.put("toolCalls", toolCallMaps(output.toolCalls()));
        }
        put(map, "finishReason", output.finishReason());
        if (output.inputTokens() != null || output.outputTokens() != null) {
            Map<String, Object> usage = new LinkedHashMap<>();
            put(usage, "input", output.inputTokens());
            put(usage, "output", output.outputTokens());
            map.put("tokenUsage", usage);
        }
        return map;
    }

    /** The input a corpus map stands for (roles case-insensitive, arguments a string or a map). */
    public static ChatSimulationInput inputFromMap(Map<?, ?> map) {
        List<Message> messages = new ArrayList<>();
        for (Object item : list(map.get("messages"))) {
            Map<?, ?> m = (Map<?, ?>) item;
            Object role = m.get("role");
            if (role == null) {
                throw new IllegalArgumentException("Corpus message without a role: " + m);
            }
            messages.add(new Message(
                    role.toString().toUpperCase(Locale.ROOT),
                    string(m.get("text")),
                    toolCallsFromMaps(m.get("toolCalls")),
                    string(m.get("toolCallId")),
                    string(m.get("toolName"))));
        }
        List<String> tools = map.get("tools") == null
                ? null
                : list(map.get("tools")).stream().map(Object::toString).toList();
        return new ChatSimulationInput(messages, tools);
    }

    /** The output a corpus map stands for. */
    public static ChatSimulationOutput outputFromMap(Map<?, ?> map) {
        Map<?, ?> usage = map.get("tokenUsage") instanceof Map<?, ?> u ? u : Map.of();
        return new ChatSimulationOutput(
                string(map.get("text")),
                toolCallsFromMaps(map.get("toolCalls")),
                string(map.get("finishReason")),
                integer(usage.get("input")),
                integer(usage.get("output")));
    }

    private static List<Map<String, Object>> toolCallMaps(List<ToolCall> calls) {
        return calls.stream().map(c -> {
            Map<String, Object> call = new LinkedHashMap<>();
            put(call, "id", c.id());
            put(call, "name", c.name());
            put(call, "arguments", c.arguments());
            return call;
        }).toList();
    }

    private static List<ToolCall> toolCallsFromMaps(Object value) {
        if (value == null) {
            return null;
        }
        return list(value).stream().map(item -> {
            Map<?, ?> c = (Map<?, ?>) item;
            return new ToolCall(string(c.get("id")), string(c.get("name")), Json.arguments(c.get("arguments")));
        }).toList();
    }

    private static List<?> list(Object value) {
        return value instanceof List<?> l ? l : List.of();
    }

    private static String string(Object value) {
        return value == null ? null : value.toString();
    }

    private static Integer integer(Object value) {
        return value instanceof Number n ? n.intValue() : value == null ? null : Integer.valueOf(value.toString());
    }

    private static void put(Map<String, Object> map, String key, Object value) {
        if (value != null) {
            map.put(key, value);
        }
    }

}
