package io.casehub.langchain4j.template;

import io.casehub.template.registry.TemplateMatch;
import io.casehub.template.registry.TemplateMatch.Matched;
import io.casehub.template.registry.TemplateMatch.NearMiss;
import io.casehub.template.registry.TemplateMatch.Unmatched;
import io.casehub.template.registry.UnifiedTemplateRegistry;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Matches a model's answer against the templates of one namespace.
 *
 * <p>Models rarely answer with the bare sentence: they wrap it ("Sure! … Let me know …"). The whole
 * text is tried first; when it is not a match, each sentence and line is tried in order and the first
 * match wins. Without any match the first near miss is returned (whole text first), else
 * {@link Unmatched} with the original text. An unknown namespace is a developer error and propagates
 * platform's {@link IllegalArgumentException}.
 */
public final class TemplateExtractor {

    /**
     * A sentence ends at {@code . ! ?} followed by whitespace and an upper-case letter or a quote, unless
     * the word before is a common abbreviation; or at a line break. "account No. 12345" and
     * "Mr. Smith" stay whole: a split inside a value would bind a truncated value without any error.
     */
    private static final Pattern SENTENCE_BREAK = Pattern.compile(
            "(?<=[.!?])"
            + "(?<!(?:^|[\\s(])(?i:mr|mrs|ms|dr|prof|st|jr|sr|no|nr|vs|etc|inc|ltd|co|corp|e\\.g|i\\.e)\\.)"
            + "\\s+(?=[\\p{Lu}\"'\u201C])|\\R+");
    private static final Pattern TRAILING_PUNCTUATION = Pattern.compile("[.!?]+$");

    private final UnifiedTemplateRegistry registry;

    public TemplateExtractor(UnifiedTemplateRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public TemplateMatch extract(String namespace, String text) {
        Objects.requireNonNull(namespace, "namespace");
        String original = text == null ? "" : text;
        String whole = clean(original);
        TemplateMatch first = registry.match(namespace, whole);
        if (first instanceof Matched) {
            return first;
        }
        NearMiss nearMiss = first instanceof NearMiss n ? n : null;
        for (String part : SENTENCE_BREAK.split(whole)) {
            String sentence = clean(part);
            if (sentence.isEmpty() || sentence.equals(whole)) {
                continue;
            }
            TemplateMatch match = registry.match(namespace, sentence);
            if (match instanceof Matched) {
                return match;
            }
            if (nearMiss == null && match instanceof NearMiss n) {
                nearMiss = n;
            }
        }
        return nearMiss != null ? nearMiss : new Unmatched(original);
    }

    /** Trims and drops end-of-sentence punctuation, which would otherwise end up in the last field. */
    private static String clean(String text) {
        return TRAILING_PUNCTUATION.matcher(text.strip()).replaceAll("").strip();
    }

    public UnifiedTemplateRegistry registry() {
        return registry;
    }
}
