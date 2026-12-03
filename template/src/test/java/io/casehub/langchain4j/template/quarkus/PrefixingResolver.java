package io.casehub.langchain4j.template.quarkus;

import io.casehub.template.registry.MessageFormatResolver;
import io.casehub.template.registry.MessageFormatSchema;

import java.util.Map;
import java.util.TreeMap;

/** Stands in for platform's ICU MessageFormat 2 resolver: renders "MF2 <values>". */
@jakarta.inject.Singleton
public class PrefixingResolver implements MessageFormatResolver {

    record Compiled(String pattern) implements CompiledMessage {}

    @Override
    public CompiledMessage compile(String pattern, String languageTag) {
        return new Compiled(pattern);
    }

    @Override
    public String format(CompiledMessage compiledMessage, Map<String, String> values) {
        return "MF2 " + new TreeMap<>(values);
    }

    @Override
    public MessageFormatSchema extractSchema(String pattern) {
        return new MessageFormatSchema(pattern, null, null);
    }
}
