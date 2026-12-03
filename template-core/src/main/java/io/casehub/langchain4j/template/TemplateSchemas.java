package io.casehub.langchain4j.template;

import io.casehub.template.registry.TemplateSchema;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import io.casehub.yaml.core.resolver.VariableConstraint;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The expected answer forms of a namespace as prompt text, for a system message:
 *
 * <pre>
 * Answer with exactly one of these sentences, filling in the placeholders:
 * - "I approve the transfer of ${amount} to account ${account}"
 * - "Set the priority to ${level}" (level: one of HIGH, LOW)
 * </pre>
 *
 * Optional variables are marked ({@code (note: optional)}) so the model does not invent a value.
 */
public final class TemplateSchemas {

    static final String HEADER = "Answer with exactly one of these sentences, filling in the placeholders:";

    private final UnifiedTemplateRegistry registry;

    public TemplateSchemas(UnifiedTemplateRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public String describe(String namespace) {
        return format(registry.schemas(namespace));
    }

    /** Only the named templates, in the namespace's order; an unknown name throws. */
    public String describe(String namespace, Collection<String> templates) {
        Set<String> wanted = new LinkedHashSet<>(templates);
        List<TemplateSchema> schemas = registry.schemas(namespace).stream()
                .filter(schema -> wanted.contains(schema.templateName()))
                .toList();
        Set<String> found = schemas.stream().map(TemplateSchema::templateName).collect(Collectors.toSet());
        wanted.removeAll(found);
        if (!wanted.isEmpty()) {
            throw new IllegalArgumentException("Namespace '" + namespace + "' has no templates " + wanted);
        }
        return format(schemas);
    }

    private static String format(List<TemplateSchema> schemas) {
        StringBuilder text = new StringBuilder(HEADER);
        for (TemplateSchema schema : schemas) {
            if (schema.patterns().isEmpty()) {
                continue;
            }
            text.append("\n- \"").append(schema.patterns().get(0)).append('"');
            String notes = schema.variables().entrySet().stream()
                    .map(e -> note(e.getKey(), e.getValue()))
                    .filter(note -> !note.isEmpty())
                    .collect(Collectors.joining("; "));
            if (!notes.isEmpty()) {
                text.append(" (").append(notes).append(')');
            }
        }
        return text.toString();
    }

    /** {@code "level: optional, one of HIGH, LOW"}; empty for a required free-text variable. */
    private static String note(String name, VariableConstraint constraint) {
        List<String> parts = new java.util.ArrayList<>();
        if (!constraint.required()) {
            parts.add("optional");
        }
        if (constraint instanceof VariableConstraint.EnumConstraint enumConstraint) {
            parts.add("one of " + enumConstraint.values().stream().sorted().collect(Collectors.joining(", ")));
        }
        return parts.isEmpty() ? "" : name + ": " + String.join(", ", parts);
    }
}
