package dev.agentscope.common;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class JsonTest {
    @Test void argumentBindingIsIndependentOfObjectKeyOrderAndWhitespace() {
        assertEquals(Json.hash(Json.object("{\"b\":2, \"a\":{\"z\":1,\"x\":3}}")),Json.hash(Json.object("{\"a\":{\"x\":3,\"z\":1},\"b\":2}")));
        assertNotEquals(Json.hash(Map.of("body","Approved")),Json.hash(Map.of("body","Changed")));
    }
    @Test void proposedArgumentsCannotBeMutatedThroughTheOriginalNestedContainer() {
        var nested=new ArrayList<>(List.of("original"));var source=new HashMap<String,Object>();source.put("values",nested);
        var frozen=Json.freeze(source);nested.set(0,"changed");
        assertEquals(List.of("original"),frozen.get("values"));assertThrows(UnsupportedOperationException.class,()->frozen.put("x",1));
    }
}
