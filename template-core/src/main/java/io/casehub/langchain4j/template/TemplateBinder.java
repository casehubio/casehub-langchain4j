package io.casehub.langchain4j.template;

import io.casehub.template.registry.TemplateMatch.Matched;
import io.casehub.template.registry.TemplateSchema;
import io.casehub.template.registry.UnifiedTemplateRegistry;
import io.casehub.yaml.core.resolver.VariableConstraint;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Binds a template match to a record type: one {@link Template @Template} record, or a sealed interface
 * whose permitted records are each {@code @Template}. Template variables arrive as strings; components
 * may be {@code String}, an enum (by name, case-insensitive), {@code int}, {@code long}, {@code double},
 * {@code boolean} (or boxed), {@link BigDecimal} or {@link BigInteger}.
 *
 * <p>Values are never guessed: a value that does not convert is a {@link Binding.Failed}. Numbers
 * tolerate prose formatting (currency symbols {@code £ $ €}, {@code _}, commas as thousands separators)
 * but not scaling suffixes ({@code 5k}), decimal commas ({@code 1,5}) or exponents ({@code 1e3}); a dot
 * is the decimal point. Type errors are developer errors and throw
 * {@link IllegalStateException}.
 */
public final class TemplateBinder<T> {

    private static final Pattern NUMBER_NOISE = Pattern.compile("[£$€_\\s]");
    /** Plain digits, or commas only as thousands separators; optional decimals; no exponent. */
    private static final Pattern PROSE_NUMBER = Pattern.compile("[+-]?(\\d{1,3}(,\\d{3})+|\\d+)(\\.\\d+)?");
    private static final Set<Class<?>> SCALARS = Set.of(String.class, int.class, Integer.class, long.class,
            Long.class, double.class, Double.class, boolean.class, Boolean.class, BigDecimal.class, BigInteger.class);

    /** Outcome of binding one match. */
    public sealed interface Binding<T> {
        record Bound<T>(T value) implements Binding<T> {}

        record Failed<T>(BindingFailure failure) implements Binding<T> {}

        /** The match is for a template this type does not map. */
        record NotMapped<T>() implements Binding<T> {}
    }

    private final Class<T> type;
    private final Map<String, Class<? extends Record>> recordsByTemplate;
    private final Set<String> validatedNamespaces = ConcurrentHashMap.newKeySet();

    private TemplateBinder(Class<T> type, Map<String, Class<? extends Record>> recordsByTemplate) {
        this.type = type;
        this.recordsByTemplate = recordsByTemplate;
    }

    public static <T> TemplateBinder<T> of(Class<T> type) {
        Objects.requireNonNull(type, "type");
        Map<String, Class<? extends Record>> records = new LinkedHashMap<>();
        if (type.isRecord()) {
            addRecord(records, type);
        } else if (type.isInterface() && type.isSealed()) {
            for (Class<?> permitted : type.getPermittedSubclasses()) {
                if (!permitted.isRecord()) {
                    throw new IllegalStateException(type.getName() + " permits " + permitted.getName()
                            + ", which is not a @Template record");
                }
                addRecord(records, permitted);
            }
        } else {
            throw new IllegalStateException(type.getName()
                    + " must be a @Template record or a sealed interface of @Template records");
        }
        return new TemplateBinder<>(type, Collections.unmodifiableMap(records));
    }

    @SuppressWarnings("unchecked")
    private static void addRecord(Map<String, Class<? extends Record>> records, Class<?> recordType) {
        Template template = recordType.getAnnotation(Template.class);
        if (template == null) {
            throw new IllegalStateException(recordType.getName() + " is not annotated with @Template");
        }
        for (RecordComponent component : recordType.getRecordComponents()) {
            Class<?> componentType = component.getType();
            if (!SCALARS.contains(componentType) && !componentType.isEnum()) {
                throw new IllegalStateException(recordType.getName() + "." + component.getName()
                        + " has unsupported type " + componentType.getName());
            }
        }
        if (records.putIfAbsent(template.value(), (Class<? extends Record>) recordType) != null) {
            throw new IllegalStateException("Template '" + template.value() + "' is mapped by two records: "
                    + records.get(template.value()).getName() + " and " + recordType.getName());
        }
    }

    /** The template names this type maps. */
    public Set<String> templates() {
        return recordsByTemplate.keySet();
    }

    public Class<T> type() {
        return type;
    }

    /**
     * Checks the mapped records against the namespace's templates (once per namespace): each template
     * exists, every required variable has a component, every component has a variable, and no optional
     * variable maps to a primitive.
     *
     * <p>The result is cached per namespace for this binder's lifetime: namespaces are loaded at startup,
     * and seeding variations adds patterns without changing variables. An application that re-registers
     * a namespace with different variables at runtime should use a new {@link TemplateAnswers}.
     */
    public void validateAgainst(UnifiedTemplateRegistry registry, String namespace) {
        if (validatedNamespaces.contains(namespace)) {
            return;
        }
        for (var entry : recordsByTemplate.entrySet()) {
            String templateName = entry.getKey();
            Class<? extends Record> recordType = entry.getValue();
            TemplateSchema schema = registry.schema(namespace, templateName)
                    .orElseThrow(() -> new IllegalStateException(recordType.getName() + " maps template '"
                            + templateName + "', which namespace '" + namespace + "' does not define"));
            Map<String, VariableConstraint> variables = schema.variables();
            Map<String, RecordComponent> components = new LinkedHashMap<>();
            for (RecordComponent component : recordType.getRecordComponents()) {
                components.put(component.getName(), component);
            }
            for (var variable : variables.entrySet()) {
                RecordComponent component = components.get(variable.getKey());
                if (component == null) {
                    if (variable.getValue().required()) {
                        throw new IllegalStateException(recordType.getName() + " has no component for required variable '"
                                + variable.getKey() + "' of template '" + templateName + "'");
                    }
                } else if (!variable.getValue().required() && component.getType().isPrimitive()) {
                    throw new IllegalStateException(recordType.getName() + "." + component.getName()
                            + " is primitive but variable '" + variable.getKey() + "' is optional");
                }
            }
            for (String name : components.keySet()) {
                if (!variables.containsKey(name)) {
                    throw new IllegalStateException(recordType.getName() + "." + name
                            + " has no variable in template '" + templateName + "'");
                }
            }
        }
        validatedNamespaces.add(namespace);
    }

    public Binding<T> bind(Matched match) {
        Objects.requireNonNull(match, "match");
        Class<? extends Record> recordType = recordsByTemplate.get(match.templateName());
        if (recordType == null) {
            return new Binding.NotMapped<>();
        }
        RecordComponent[] components = recordType.getRecordComponents();
        Object[] args = new Object[components.length];
        for (int i = 0; i < components.length; i++) {
            RecordComponent component = components[i];
            String raw = match.fields().get(component.getName());
            Class<?> componentType = component.getType();
            if (raw == null || raw.isBlank()) {
                if (componentType.isPrimitive()) {
                    return failed(match, component, raw);
                }
                args[i] = null;
                continue;
            }
            Object value = convert(raw.strip(), componentType);
            if (value == null) {
                return failed(match, component, raw);
            }
            args[i] = value;
        }
        return new Binding.Bound<>(type.cast(construct(recordType, components, args)));
    }

    private Binding<T> failed(Matched match, RecordComponent component, String raw) {
        return new Binding.Failed<>(new BindingFailure(match.templateName(), component.getName(),
                raw == null ? "" : raw, component.getType().getSimpleName()));
    }

    /** Converts or returns {@code null} when the value does not fit the type. */
    private static Object convert(String raw, Class<?> type) {
        try {
            if (type == String.class) {
                return raw;
            }
            if (type.isEnum()) {
                for (Object constant : type.getEnumConstants()) {
                    if (((Enum<?>) constant).name().equalsIgnoreCase(raw)) {
                        return constant;
                    }
                }
                return null;
            }
            if (type == boolean.class || type == Boolean.class) {
                return switch (raw.toLowerCase(Locale.ROOT)) {
                    case "true", "yes" -> Boolean.TRUE;
                    case "false", "no" -> Boolean.FALSE;
                    default -> null;
                };
            }
            String digits = NUMBER_NOISE.matcher(raw).replaceAll("");
            if (!PROSE_NUMBER.matcher(digits).matches()) {
                return null;   // "1,5", "€5,00", "1e3": ambiguous or not prose, never guessed
            }
            BigDecimal number = new BigDecimal(digits.replace(",", ""));
            if (type == BigDecimal.class) {
                return number;
            }
            if (type == BigInteger.class) {
                return number.toBigIntegerExact();
            }
            if (type == int.class || type == Integer.class) {
                return number.intValueExact();
            }
            if (type == long.class || type == Long.class) {
                return number.longValueExact();
            }
            if (type == double.class || type == Double.class) {
                return number.doubleValue();
            }
            return null;
        } catch (NumberFormatException | ArithmeticException e) {
            return null;
        }
    }

    private static Object construct(Class<? extends Record> recordType, RecordComponent[] components, Object[] args) {
        Class<?>[] types = Arrays.stream(components).map(RecordComponent::getType).toArray(Class<?>[]::new);
        try {
            Constructor<? extends Record> constructor = recordType.getDeclaredConstructor(types);
            constructor.setAccessible(true);
            return constructor.newInstance(args);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("Constructing " + recordType.getName() + " failed", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot construct " + recordType.getName(), e);
        }
    }
}
