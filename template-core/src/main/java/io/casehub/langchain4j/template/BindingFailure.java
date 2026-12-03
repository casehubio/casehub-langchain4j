package io.casehub.langchain4j.template;

/** A matched field whose value does not convert to the record component's type. */
public record BindingFailure(String template, String field, String value, String expectedType) {}
