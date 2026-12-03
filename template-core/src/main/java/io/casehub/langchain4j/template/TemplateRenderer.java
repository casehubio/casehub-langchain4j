package io.casehub.langchain4j.template;

import io.casehub.template.registry.UnifiedTemplateRegistry;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Renders values into a template's sentence, for use as an ordinary prompt variable:
 * {@code renderer.render("payments", "approve-transfer", Map.of("amount", 500, "account", "X-1"))}.
 * Unknown namespaces or templates propagate platform's exception (a developer error).
 */
public final class TemplateRenderer {

    private final UnifiedTemplateRegistry registry;

    public TemplateRenderer(UnifiedTemplateRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    /** {@code BigDecimal} renders plain, enums by name, everything else by {@code String.valueOf}; nulls are omitted. */
    public String render(String namespace, String template, Map<String, ?> values) {
        Objects.requireNonNull(values, "values");
        Map<String, String> strings = new LinkedHashMap<>();
        values.forEach((name, value) -> {
            if (value != null) {
                strings.put(name, asString(value));
            }
        });
        return registry.generate(namespace, template, strings);
    }

    /** Renders a {@link Template @Template} record: the inverse of extraction. */
    public String render(String namespace, Record value) {
        Objects.requireNonNull(value, "value");
        Template template = value.getClass().getAnnotation(Template.class);
        if (template == null) {
            throw new IllegalArgumentException(value.getClass().getName() + " is not annotated with @Template");
        }
        Map<String, Object> values = new LinkedHashMap<>();
        for (RecordComponent component : value.getClass().getRecordComponents()) {
            try {
                component.getAccessor().setAccessible(true);
                values.put(component.getName(), component.getAccessor().invoke(value));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot read " + value.getClass().getName() + "." + component.getName(), e);
            }
        }
        return render(namespace, template.value(), values);
    }

    private static String asString(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal.toPlainString();
        }
        if (value instanceof Enum<?> constant) {
            return constant.name();
        }
        return String.valueOf(value);
    }
}
