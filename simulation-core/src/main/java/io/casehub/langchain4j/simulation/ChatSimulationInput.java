package io.casehub.langchain4j.simulation;

import java.util.List;

/**
 * One model call as the corpus sees it: the whole request, in order, and the names of the tools
 * offered. Absent values are {@code null}.
 *
 * @param messages every message of the request, system message included
 * @param tools names of the tool specifications offered, or {@code null} when none
 */
public record ChatSimulationInput(List<Message> messages, List<String> tools) {

    public ChatSimulationInput {
        messages = messages == null ? List.of() : List.copyOf(messages);
        tools = tools == null || tools.isEmpty() ? null : List.copyOf(tools);
    }

    /**
     * One message. {@code role} is {@code SYSTEM}, {@code USER}, {@code AI} or {@code TOOL}.
     *
     * @param toolCalls the tool calls of an {@code AI} message
     * @param toolCallId the call a {@code TOOL} message answers
     * @param toolName the tool a {@code TOOL} message answers for
     */
    public record Message(String role, String text, List<ToolCall> toolCalls, String toolCallId, String toolName) {

        public Message {
            toolCalls = toolCalls == null || toolCalls.isEmpty() ? null : List.copyOf(toolCalls);
        }
    }

    /** A tool call; {@code arguments} is the JSON string the model produced. */
    public record ToolCall(String id, String name, String arguments) {}
}
