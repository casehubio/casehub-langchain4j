package io.casehub.langchain4j.simulation.spring;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import io.casehub.langchain4j.simulation.CapturingChatModelListener;
import io.casehub.langchain4j.simulation.ChatKeys;
import io.casehub.langchain4j.simulation.ChatSimulation;
import io.casehub.langchain4j.simulation.SimulatedChatModel;
import io.casehub.langchain4j.simulation.SimulatedStreamingChatModel;
import io.casehub.langchain4j.simulation.SimulationProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Agent simulation for Spring Boot, active only when {@value SimulationProperties#MODE} says so.
 *
 * <p>{@code replay} replaces every {@link ChatModel} and {@link StreamingChatModel} bean with a
 * simulated one answering from {@value SimulationProperties#CONFIG}, keeping the replaced bean's
 * listeners. {@code capture} registers a listener bean that the LangChain4j Spring starters attach to
 * the models they build, writing each exchange to {@value SimulationProperties#CAPTURE_FILE}.
 */
@AutoConfiguration
@ConditionalOnClass(ChatModel.class)
public class SimulationAutoConfiguration {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = SimulationProperties.MODE, havingValue = "replay")
    static class Replay {

        @Bean
        ChatSimulation chatSimulation(Environment environment) {
            String config = environment.getProperty(SimulationProperties.CONFIG);
            if (config == null || config.isBlank()) {
                throw new IllegalStateException("casehub.langchain4j.simulation.mode=replay needs "
                        + SimulationProperties.CONFIG + " — the platform simulation.yaml to answer from");
            }
            return ChatSimulation.load(config, ChatKeys.named(key(environment)));
        }

        @Bean
        static BeanPostProcessor simulationBeanPostProcessor(ObjectProvider<ChatSimulation> simulation) {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (bean instanceof ChatModel model && !(bean instanceof SimulatedChatModel)) {
                        return SimulatedChatModel.builder()
                                .simulation(simulation.getObject())
                                .listeners(model.listeners())
                                .build();
                    }
                    if (bean instanceof StreamingChatModel model && !(bean instanceof SimulatedStreamingChatModel)) {
                        return SimulatedStreamingChatModel.builder()
                                .simulation(simulation.getObject())
                                .listeners(model.listeners())
                                .build();
                    }
                    return bean;
                }
            };
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = SimulationProperties.MODE, havingValue = "capture")
    static class Capture {

        @Bean
        CapturingChatModelListener capturingChatModelListener(Environment environment) {
            String file = environment.getProperty(SimulationProperties.CAPTURE_FILE);
            if (file == null || file.isBlank()) {
                throw new IllegalStateException("casehub.langchain4j.simulation.mode=capture needs "
                        + SimulationProperties.CAPTURE_FILE + " — the corpus file to write");
            }
            return CapturingChatModelListener.toFile(file, ChatKeys.named(key(environment)));
        }
    }

    private static String key(Environment environment) {
        return environment.getProperty(SimulationProperties.KEY, "conversation");
    }
}
