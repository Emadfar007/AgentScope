package dev.agentscope.common;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.MapperFeature;

public final class Json {
    private Json() {}
    public static final JsonMapper MAPPER=JsonMapper.builder()
        .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
        .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY).build();
    public static String write(Object value) { return MAPPER.writeValueAsString(value); }
    public static Map<String,Object> object(String text) {
        @SuppressWarnings("unchecked") Map<String,Object> map=MAPPER.readValue(text,Map.class);
        return freeze(map);
    }
    public static String hash(Object value) { return sha256(write(value)); }
    public static String sha256(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException("Required SHA-256 unavailable",e); }
    }
    public static Map<String,Object> freeze(Map<String,?> input) {
        TreeMap<String,Object> result=new TreeMap<>();
        input.forEach((key,value)->result.put(key,freezeValue(value)));
        return Collections.unmodifiableMap(result);
    }
    private static Object freezeValue(Object value) {
        if(value instanceof Map<?,?> map) {
            TreeMap<String,Object> result=new TreeMap<>();
            map.forEach((key,item)->result.put(String.valueOf(key),freezeValue(item)));
            return Collections.unmodifiableMap(result);
        }
        if(value instanceof Collection<?> list) return list.stream().map(Json::freezeValue).toList();
        if(value==null || value instanceof String || value instanceof Number || value instanceof Boolean) return value;
        throw new IllegalArgumentException("Non-JSON argument value: "+value.getClass().getSimpleName());
    }
}
