package io.casehub.langchain4j.simulation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CaptureTest {

    /** Answers "answer to: <question>", with the capturing listener attached. */
    static ChatModel fakeModel(ChatModelListener listener) {
        return new ChatModel() {
            @Override
            public ChatResponse doChat(ChatRequest request) {
                String question = ((UserMessage) request.messages().get(request.messages().size() - 1)).singleText();
                return ChatResponse.builder().aiMessage(AiMessage.from("answer to: " + question)).build();
            }

            @Override
            public List<ChatModelListener> listeners() {
                return List.of(listener);
            }
        };
    }

    static ChatRequest ask(String text) {
        return ChatRequest.builder().messages(UserMessage.from(text)).build();
    }

    static Path simulationConfig(Path dir, Path captured) throws Exception {
        Path config = dir.resolve("simulation.yaml");
        Files.writeString(config, """
                methods:
                  chat-model.chat:
                    strategy: key
                    corpus-files:
                      - %s
                """.formatted(captured));
        return config;
    }

    @SuppressWarnings("unchecked")
    static List<Object> records(Path file) throws Exception {
        Map<String, Object> root = new ObjectMapper(new YAMLFactory()).readValue(file.toFile(), Map.class);
        return (List<Object>) root.get("chat-model.chat");
    }

    @Test
    void captureThenReplay_sameAnswer(@TempDir Path dir) throws Exception {
        Path captured = dir.resolve("captured.yaml");
        fakeModel(CapturingChatModelListener.toFile(captured.toString(), ChatKeys.conversation())).chat(ask("q1"));

        ChatModel replay = SimulatedChatModel.builder().config(simulationConfig(dir, captured).toString()).build();

        assertThat(replay.chat(ask("q1")).aiMessage().text()).isEqualTo("answer to: q1");
    }

    @Test
    void captureTwice_sameFile_bothRunsReplay(@TempDir Path dir) throws Exception {
        Path captured = dir.resolve("captured.yaml");
        fakeModel(CapturingChatModelListener.toFile("file:" + captured, ChatKeys.conversation())).chat(ask("first"));
        ChatModel secondRun = fakeModel(CapturingChatModelListener.toFile(captured.toString(), ChatKeys.conversation()));
        secondRun.chat(ask("second"));
        secondRun.chat(ask("first"));

        assertThat(records(captured)).hasSize(2);
        ChatModel replay = SimulatedChatModel.builder().config(simulationConfig(dir, captured).toString()).build();
        assertThat(replay.chat(ask("first")).aiMessage().text()).isEqualTo("answer to: first");
        assertThat(replay.chat(ask("second")).aiMessage().text()).isEqualTo("answer to: second");
    }

    @Test
    void concurrentCaptures_fileStaysValid(@TempDir Path dir) throws Exception {
        Path captured = dir.resolve("captured.yaml");
        ChatModel model = fakeModel(CapturingChatModelListener.toFile(captured.toString(), ChatKeys.conversation()));
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 16; i++) {
                String question = "question " + i;
                futures.add(pool.submit(() -> model.chat(ask(question))));
            }
            for (Future<?> f : futures) {
                f.get();
            }
        } finally {
            pool.shutdown();
        }

        assertThat(records(captured)).hasSize(16);
    }

    @Test
    void captureFailure_doesNotFailCall(@TempDir Path dir) throws Exception {
        Path locked = Files.createDirectory(dir.resolve("locked"));
        Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("r-xr-xr-x"));
        try {
            ChatModel model = fakeModel(
                    CapturingChatModelListener.toFile(locked.resolve("captured.yaml").toString(), ChatKeys.conversation()));

            assertThat(model.chat(ask("still answered")).aiMessage().text()).isEqualTo("answer to: still answered");
        } finally {
            Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
    }

    @Test
    void toFile_rejectsClasspath() {
        assertThatThrownBy(() -> CapturingChatModelListener.toFile("classpath:x.yaml", ChatKeys.conversation()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void existingUnreadableFile_failsNamingIt(@TempDir Path dir) throws Exception {
        Path broken = dir.resolve("broken.yaml");
        Files.writeString(broken, "chat-model.chat: [ { unclosed");

        assertThatThrownBy(() -> new CorpusFileWriter(broken))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(broken.toString());
    }

    @Test
    void twoWritersOnOneFile_keepEveryRecord(@TempDir Path dir) throws Exception {
        Path captured = dir.resolve("captured.yaml");
        CorpusFileWriter contextA = new CorpusFileWriter(captured);
        CorpusFileWriter contextB = new CorpusFileWriter(captured);

        contextA.append("k1", Map.of("messages", List.of()), Map.of("text", "one"));
        contextB.append("k2", Map.of("messages", List.of()), Map.of("text", "two"));
        contextA.append("k3", Map.of("messages", List.of()), Map.of("text", "three"));
        boolean duplicate = contextB.append("k1", Map.of("messages", List.of()), Map.of("text", "again"));

        assertThat(records(captured)).hasSize(3);
        assertThat(duplicate).isFalse();
    }
}
