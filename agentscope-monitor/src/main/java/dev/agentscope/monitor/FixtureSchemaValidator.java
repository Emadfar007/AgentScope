package dev.agentscope.monitor;

import java.util.*;

/** Validates the intentionally restricted JSON Schema vocabulary used by the nine fixture tools. */
final class FixtureSchemaValidator {
    private FixtureSchemaValidator() {}
    static void validate(Map<String,Object> schema,Map<String,Object> arguments) {
        if(!"object".equals(schema.get("type"))) throw new IllegalArgumentException("Tool schema must describe an object");
        validateValue(schema,arguments,"arguments");
    }
    private static void validateValue(Map<?,?> schema,Object value,String location) {
        if(schema.get("anyOf") instanceof List<?> alternatives) {
            boolean valid=false;
            for(Object alternative:alternatives) if(alternative instanceof Map<?,?> candidate) {
                try {validateValue(candidate,value,location);valid=true;break;}catch(IllegalArgumentException rejected) { /* Try the next declared alternative. */ }
            }
            if(!valid)throw new IllegalArgumentException(location+" does not match any permitted schema alternative");
        }
        Object type=schema.get("type");
        if(type instanceof String name) {
            boolean matches=switch(name) {
                case "string" -> value instanceof String;
                case "object" -> value instanceof Map<?,?>;
                case "array" -> value instanceof List<?>;
                case "boolean" -> value instanceof Boolean;
                case "number" -> value instanceof Number;
                case "integer" -> value instanceof Number n && n.doubleValue()==Math.rint(n.doubleValue());
                case "null" -> value==null;
                default -> throw new IllegalArgumentException("Unsupported fixture schema type: "+name);
            };
            if(!matches) throw new IllegalArgumentException(location+" must be "+name);
        }
        if(schema.get("enum") instanceof List<?> choices && !choices.contains(value)) throw new IllegalArgumentException(location+" is not an allowed value");
        if(value instanceof String text) {
            if(schema.get("minLength") instanceof Number min && text.length()<min.intValue()) throw new IllegalArgumentException(location+" is too short");
            if(schema.get("maxLength") instanceof Number max && text.length()>max.intValue()) throw new IllegalArgumentException(location+" is too long");
        }
        if(value instanceof Map<?,?> map) {
            if(schema.get("required") instanceof List<?> required) for(Object key:required) if(!map.containsKey(key)) throw new IllegalArgumentException(location+" missing required field "+key);
            Map<?,?> properties=schema.get("properties") instanceof Map<?,?> p?p:Map.of();
            if(Boolean.FALSE.equals(schema.get("additionalProperties"))) for(Object key:map.keySet()) if(!properties.containsKey(key)) throw new IllegalArgumentException(location+" has unknown field "+key);
            for(var entry:properties.entrySet()) if(map.containsKey(entry.getKey()) && entry.getValue() instanceof Map<?,?> sub) validateValue(sub,map.get(entry.getKey()),location+"."+entry.getKey());
        }
        if(value instanceof List<?> list) {
            if(schema.get("maxItems") instanceof Number max && list.size()>max.intValue()) throw new IllegalArgumentException(location+" has too many items");
            if(schema.get("items") instanceof Map<?,?> itemSchema) for(int i=0;i<list.size();i++) validateValue(itemSchema,list.get(i),location+"["+i+"]");
        }
        if(value instanceof Number n) {
            if(schema.get("minimum") instanceof Number min && n.doubleValue()<min.doubleValue()) throw new IllegalArgumentException(location+" is below its minimum");
            if(schema.get("maximum") instanceof Number max && n.doubleValue()>max.doubleValue()) throw new IllegalArgumentException(location+" is above its maximum");
        }
    }
}
