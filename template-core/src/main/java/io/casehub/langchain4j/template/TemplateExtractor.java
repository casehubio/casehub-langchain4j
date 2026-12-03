package io.casehub.langchain4j.template;

import io.casehub.template.registry.TemplateMatch;
import io.casehub.template.registry.TemplateMatch.Matched;
import io.casehub.template.registry.TemplateMatch.NearMiss;
import io.casehub.template.registry.TemplateMatch.Unmatched;
import io.casehub.template.registry.UnifiedTemplateRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Matches a model's answer against the templates of one namespace.
 *
 * <p>Models rarely answer with the bare sentence: they wrap it ("Sure! … Let me know …"). The whole
 * text is tried first; when it is not a match, each sentence and line is tried in order and the first
 * match wins (with expected templates given, the first match of one of them). Without any match the first near miss is returned (whole text first), else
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
        return extract(namespace, text, null);
    }

    /**
     * Like {@link #extract(String, String)}, but prefers the expected templates: a later sentence matching
     * one of them wins over an earlier sentence matching another template of the namespace. Without any
     * expected match, the first match of any template is returned (the caller sees which one).
     */
    public TemplateMatch extract(String namespace, String text, Set<String> expectedTemplates) {
        Objects.requireNonNull(namespace, "namespace");
        String original = text == null ? "" : text;
        String whole = clean(original);
        List<String> candidates = new ArrayList<>();
        candidates.add(whole);
        for (String part : SENTENCE_BREAK.split(whole)) {
            String sentence = clean(part);
            if (!sentence.isEmpty() && !sentence.equals(whole)) {
                candidates.add(sentence);
            }
        }
        Matched firstMatch = null;
        NearMiss nearMiss = null;
        for (String candidate : candidates) {
            TemplateMatch match = registry.match(namespace, candidate);
            if (match instanceof Matched matched) {
                if (expectedTemplates == null || expectedTemplates.contains(matched.templateName())) {
                    return matched;
                }
                if (firstMatch == null) {
                    firstMatch = matched;
                }
            } else if (nearMiss == null && match instanceof NearMiss n) {
                nearMiss = n;
            }
        }
        if (firstMatch != null) {
            return firstMatch;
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
