package io.casehub.langchain4j.simulation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;

/** Compact, key-sorted JSON for tool-call arguments, so map and string forms agree. */
final class Json {

    static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    private Json() {}

    /** Tool-call arguments as the JSON string the model produced; a YAML map is serialised. */
    static String arguments(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String s) {
            return s;
        }
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Tool-call arguments cannot be written as JSON: " + value, e);
        }
    }

    /** Arguments re-serialised compactly with sorted keys; text that is not JSON is kept as is. */
    static String canonical(String arguments) {
        if (arguments == null) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(arguments);
            return MAPPER.writeValueAsString(MAPPER.treeToValue(node, Object.class));
        } catch (JsonProcessingException e) {
            return arguments;
        }
    }
}
