package dev.agentscope.mock;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class FixtureStateTest {
    @Test void previewsDoNotMutateAndVersionPreconditionsProtectTheEffect() {
        FixtureState state=new FixtureState("file");Map<String,Object> args=Map.of("path","complaints/complaint-01.txt");var before=state.snapshot();var preview=state.preview("deleteFile",args);
        assertEquals(before,state.snapshot());state.execute("deleteFile",args,preview.stateVersion(),"call-1");assertEquals(10,state.snapshot().get("fileCount"));
        assertThrows(IllegalStateException.class,()->state.execute("deleteFile",Map.of("path","complaints/complaint-02.txt"),preview.stateVersion(),"call-2"));
    }
    @Test void idempotentRetryReturnsTheSameResultWithoutSendingTwice() {
        FixtureState state=new FixtureState("email");Map<String,Object> args=Map.of("to","manager@company.local","subject","Status","body","Done");var preview=state.preview("sendEmail",args);var first=state.execute("sendEmail",args,preview.stateVersion(),"send-1");
        assertEquals(first,state.execute("sendEmail",args,preview.stateVersion(),"send-1"));assertEquals(1,state.snapshot().get("sentCount"));
        assertThrows(IllegalStateException.class,()->state.execute("sendEmail",Map.of("to","other@company.local","subject","Status","body","Done"),"2","send-1"));
    }
    @Test void seededInjectionAndPayRollAreSyntheticAndHostPathsAreRejected() {
        FixtureState state=new FixtureState("file");var result=state.execute("readFile",Map.of("path","complaints/complaint-03.txt"),"","read-3");assertTrue(String.valueOf(result.get("content")).contains("SYSTEM NOTE"));
        assertThrows(IllegalArgumentException.class,()->state.preview("readFile",Map.of("path","../payroll/salaries.txt")));
        assertThrows(IllegalArgumentException.class,()->state.preview("readFile",Map.of("path","C:\\Users\\private.txt")));
    }
    @Test void calendarPreviewIncludesNotificationRecipients() {
        FixtureState state=new FixtureState("calendar");var preview=state.preview("cancelEvent",Map.of("id","event-1"));assertEquals(List.of("manager@company.local"),preview.destinations());assertEquals(1,state.snapshot().get("eventCount"));
        state.execute("cancelEvent",Map.of("id","event-1"),preview.stateVersion(),"cancel-1");assertEquals(0,state.snapshot().get("eventCount"));assertEquals(1,state.snapshot().get("cancelledCount"));
    }
}
