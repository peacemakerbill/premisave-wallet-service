package com.premisave.wallet.commercial.util;

import tools.jackson.core.type.TypeReference;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the pieces of a parsed JSON document without casting. A provider reply arrives as Objects, and a cast such as
 * (Map<String, Object>) cannot be checked by the compiler. These helpers look at each entry and build a typed copy
 * instead, so a field of an unexpected shape reads as empty and never as a ClassCastException further on.
 */
public final class JsonValues {

    /** Asks the mapper for a JSON object as a typed map, so no unchecked conversion is needed. */
    public static final TypeReference<Map<String, Object>> OBJECT = new TypeReference<>() {};

    private JsonValues() {}

    /** The value as a map with text keys, or an empty map when it is not an object. The result is a copy. */
    public static Map<String, Object> asMap(Object value) {
        if (!(value instanceof Map<?, ?> map)) {
            return Map.of();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : map.entrySet()) {
            out.put(String.valueOf(e.getKey()), e.getValue());
        }
        return out;
    }

    /** The objects in a list, or an empty list when the value is not a list. Entries that are not objects are left out. */
    public static List<Map<String, Object>> asMaps(Object value) {
        if (!(value instanceof List<?> list)) {
            return List.of();
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object o : list) {
            if (o instanceof Map<?, ?>) {
                out.add(asMap(o));
            }
        }
        return out;
    }

    /** The first entry of a list as a map, or an empty map when the value is not a list, is empty, or starts with something else. */
    public static Map<String, Object> firstMap(Object value) {
        return value instanceof List<?> list && !list.isEmpty() ? asMap(list.get(0)) : Map.of();
    }
}
