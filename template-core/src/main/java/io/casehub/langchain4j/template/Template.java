package io.casehub.langchain4j.template;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a record as the typed form of one template: {@code @Template("approve-transfer") record
 * Approve(BigDecimal amount, String account)}. Record component names equal the template's variable
 * names. Several alternatives are a sealed interface whose permitted records each carry this annotation.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Template {

    /** The template name within its namespace. */
    String value();
}
