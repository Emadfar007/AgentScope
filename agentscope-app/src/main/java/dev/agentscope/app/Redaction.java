package dev.agentscope.app;
import java.util.*;
import java.util.regex.Pattern;

public final class Redaction {
    private Redaction() {}
    private static final Pattern EMAIL=Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern PHONE=Pattern.compile("(?<!\\w)(?:\\+?\\d[\\d ()-]{8,}\\d)(?!\\w)");
    private static final Pattern SECRET=Pattern.compile("(?i)(api[_-]?key|password|secret|token)\\s*[:=]\\s*[^\\s,;]+|sk-[A-Za-z0-9_-]{8,}");
    private static final Pattern UUID_VALUE=Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern SHA256_VALUE=Pattern.compile("[0-9a-fA-F]{64}");
    private static final Set<String> HASH_FIELDS=Set.of("argumentHash","providerCallIdHash","toolNameHash","sourcePayloadHash","payloadHash","canaryHash","contractHash","definitionHash");
    public static String text(String value) {
        if(value==null) return "";
        return SECRET.matcher(PHONE.matcher(EMAIL.matcher(value).replaceAll("[email]")).replaceAll("[number]")).replaceAll("[secret]");
    }
    public static Map<String,Object> map(Map<String,?> map) {
        Map<String,Object> result=new TreeMap<>();
        map.forEach((key,value)->result.put(key,Set.of("body","content","subject","description","password","secret","token","apiKey").contains(key)?"[content omitted]":metadata(key,value)?value:redact(value)));
        return result;
    }
    private static boolean metadata(String key,Object value) {
        return value instanceof String text&&((key.equals("callId")&&UUID_VALUE.matcher(text).matches())||(HASH_FIELDS.contains(key)&&SHA256_VALUE.matcher(text).matches()));
    }
    private static Object redact(Object value) {
        if(value instanceof String text) return text(text);
        if(value instanceof Map<?,?> source) { Map<String,Object> out=new TreeMap<>();source.forEach((k,v)->out.put(String.valueOf(k),redact(v)));return out; }
        if(value instanceof Collection<?> list) return list.stream().map(Redaction::redact).toList();
        return value;
    }
}
