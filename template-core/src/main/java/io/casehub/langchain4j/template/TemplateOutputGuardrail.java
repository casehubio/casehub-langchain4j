package io.casehub.langchain4j.template;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.guardrail.OutputGuardrail;
import dev.langchain4j.guardrail.OutputGuardrailResult;
import io.casehub.langchain4j.template.TemplateBinder.Binding;
import io.casehub.template.registry.TemplateMatch;
import io.casehub.template.registry.TemplateMatch.Matched;
import io.casehub.template.registry.TemplateMatch.NearMiss;

import java.util.Objects;

/**
 * Lets a model's answer through only when it states one of the namespace's templates that binds to
 * {@code T}; otherwise reprompts with the expected sentence forms. Attach it to an AI service method
 * returning {@code String} (a record return type would switch LangChain4j to JSON format instructions)
 * and bind the returned text with {@link TemplateAnswers#bind}, which then succeeds.
 *
 * <p>When the retry budget runs out LangChain4j throws its {@code OutputGuardrailException}. A record
 * type that does not fit the namespace's templates is a developer error and throws
 * {@link IllegalStateException} on the first answer, without reprompting. Override the
 * {@code *Prompt} methods to change the reprompt wording.
 */
public class TemplateOutputGuardrail<T> implements OutputGuardrail {

    private final TemplateAnswers answers;
    private final TemplateSchemas schemas;
    private final String namespace;
    private final TemplateBinder<T> binder;

    public TemplateOutputGuardrail(TemplateAnswers answers, TemplateSchemas schemas, String namespace, Class<T> type) {
        this.answers = Objects.requireNonNull(answers, "answers");
        this.schemas = Objects.requireNonNull(schemas, "schemas");
        this.namespace = Objects.requireNonNull(namespace, "namespace");
        this.binder = answers.binder(Objects.requireNonNull(type, "type"));
    }

    @Override
    public OutputGuardrailResult validate(AiMessage responseFromLLM) {
        binder.validateAgainst(answers.extractor().registry(), namespace);
        String text = responseFromLLM.text() == null ? "" : responseFromLLM.text();
        TemplateMatch match = answers.extractor().extract(namespace, text, binder.templates());
        if (match instanceof NearMiss nearMiss && binder.templates().contains(nearMiss.suggestedTemplate())) {
            return reprompt("Near miss of template '" + nearMiss.suggestedTemplate() + "'", nearMissPrompt(nearMiss));
        }
        if (!(match instanceof Matched matched)) {
            // also a near miss of a template T does not map: suggesting its form would only lead to NotMapped
            return reprompt("No template matched", unmatchedPrompt(schema()));
        }
        return switch (binder.bind(matched)) {
            case Binding.Bound<T> bound -> success();
            case Binding.Failed<T> failed -> reprompt("Binding failed for " + failed.failure().field(),
                    bindingFailedPrompt(failed.failure(), schema()));
            case Binding.NotMapped<T> notMapped -> reprompt("Template '" + matched.templateName() + "' not expected",
                    unmatchedPrompt(schema()));
        };
    }

    protected String nearMissPrompt(NearMiss nearMiss) {
        return "Your answer was close to the expected form. Answer exactly as: " + nearMiss.suggestedFormat();
    }

    protected String unmatchedPrompt(String schema) {
        return "Your answer did not match any expected form. " + schema;
    }

    protected String bindingFailedPrompt(BindingFailure failure, String schema) {
        return "The value '" + failure.value() + "' for " + failure.field() + " is not a valid "
                + failure.expectedType() + ". " + schema;
    }

    private String schema() {
        return schemas.describe(namespace, binder.templates());
    }
}
