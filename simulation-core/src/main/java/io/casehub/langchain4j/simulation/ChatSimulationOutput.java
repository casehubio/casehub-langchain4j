package io.casehub.langchain4j.simulation;

import io.casehub.langchain4j.simulation.ChatSimulationInput.ToolCall;
import java.util.List;

/**
 * The model's answer as the corpus stores it. Absent values are {@code null}.
 *
 * @param finishReason a LangChain4j {@code FinishReason} name
 */
public record ChatSimulationOutput(
        String text, List<ToolCall> toolCalls, String finishReason, Integer inputTokens, Integer outputTokens) {

    public ChatSimulationOutput {
        toolCalls = toolCalls == null || toolCalls.isEmpty() ? null : List.copyOf(toolCalls);
    }
}
