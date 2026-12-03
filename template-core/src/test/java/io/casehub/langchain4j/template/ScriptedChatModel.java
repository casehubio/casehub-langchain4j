package io.casehub.langchain4j.template;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Function;

/** Answers from a script (the last answer repeats) and records every request. */
final class ScriptedChatModel implements ChatModel {

    private final Deque<String> answers = new ArrayDeque<>();
    private final Function<ChatRequest, String> responder;
    private final List<ChatRequest> requests = new ArrayList<>();
    private String last = "";

    ScriptedChatModel(String... answers) {
        this.answers.addAll(List.of(answers));
        this.responder = null;
    }

    ScriptedChatModel(Function<ChatRequest, String> responder) {
        this.responder = responder;
    }

    @Override
    public synchronized ChatResponse doChat(ChatRequest request) {
        requests.add(request);
        String text;
        if (responder != null) {
            text = responder.apply(request);
        } else {
            if (!answers.isEmpty()) {
                last = answers.poll();
            }
            text = last;
        }
        return ChatResponse.builder().aiMessage(AiMessage.from(text)).build();
    }

    synchronized List<ChatRequest> requests() {
        return List.copyOf(requests);
    }

    synchronized int calls() {
        return requests.size();
    }
}
