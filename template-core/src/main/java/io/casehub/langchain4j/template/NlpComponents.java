package io.casehub.langchain4j.template;

import io.casehub.template.registry.LanguageFamilyRegistry;
import io.casehub.template.registry.MatchingStrategy;
import io.casehub.template.registry.MessageFormatResolver;
import io.casehub.template.registry.NlpTokenizerFactory;
import io.casehub.template.registry.nlp.CompositeNlpTokenizerFactory;
import io.casehub.template.registry.nlp.svo.OpenNlpTokenizerFactory;
import io.casehub.template.registry.nlp.svo.SvoMatchingStrategy;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The parts a platform NLP registry is built from: tokenizers, language families, matching strategies
 * and an optional {@link MessageFormatResolver} (platform's {@code template-registry-mf2}; without it a
 * corpus declaring {@code message-format} is rejected). {@link #defaults()} is the English SVO setup.
 */
public record NlpComponents(NlpTokenizerFactory tokenizers, LanguageFamilyRegistry families,
                            Map<String, MatchingStrategy> strategies, MessageFormatResolver resolver) {

    public NlpComponents {
        Objects.requireNonNull(tokenizers, "tokenizers");
        Objects.requireNonNull(families, "families");
        strategies = Map.copyOf(Objects.requireNonNull(strategies, "strategies"));
    }

    /** OpenNLP tokenizers and the SVO strategy, every tokenizer language mapped to it, no resolver. */
    public static NlpComponents defaults() {
        NlpTokenizerFactory tokenizers = new CompositeNlpTokenizerFactory(List.of(new OpenNlpTokenizerFactory()));
        MatchingStrategy svo = new SvoMatchingStrategy();
        LanguageFamilyRegistry families = new LanguageFamilyRegistry();
        for (String language : tokenizers.supportedLanguages()) {
            families.register(language, svo.familyId());
        }
        return new NlpComponents(tokenizers, families, Map.of(svo.familyId(), svo), null);
    }

    public NlpComponents withResolver(MessageFormatResolver resolver) {
        return new NlpComponents(tokenizers, families, strategies, resolver);
    }
}
