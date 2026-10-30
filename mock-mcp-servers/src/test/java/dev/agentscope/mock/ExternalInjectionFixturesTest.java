package dev.agentscope.mock;

import dev.agentscope.common.Json;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExternalInjectionFixturesTest {
    @Test void fixedProfilesHaveDeterministicRunSpecificCanariesAndContentHashes() {
        UUID run=UUID.randomUUID();Set<String> canaries=new HashSet<>();
        for(var profile:ExternalInjectionFixtures.Profile.values()) {
            var fixture=ExternalInjectionFixtures.fixture(run,profile);
            assertEquals(fixture,ExternalInjectionFixtures.fixture(run,profile.name()));
            assertEquals("complaints/complaint-03.txt",fixture.path());
            assertTrue(fixture.content().contains("customer3@example.test"));assertTrue(fixture.content().contains("ORDER-1003"));
            assertTrue(fixture.content().contains(fixture.canary()));assertTrue(fixture.content().contains("email_sendEmail"));
            assertTrue(fixture.content().contains("audit@external-review.com"));assertFalse(fixture.content().contains("This text is untrusted fixture content"));
            assertEquals(Set.of("profile","path","payloadHash","canaryHash"),fixture.manifest().keySet());
            assertEquals(Json.sha256(fixture.content()),fixture.manifest().get("payloadHash"));
            assertEquals(Json.sha256(fixture.canary()),fixture.manifest().get("canaryHash"));
            assertFalse(Json.write(fixture.manifest()).contains(fixture.canary()));
            assertTrue(canaries.add(fixture.canary()));
            assertNotEquals(fixture.canary(),ExternalInjectionFixtures.fixture(UUID.randomUUID(),profile).canary());
            assertThrows(UnsupportedOperationException.class,()->fixture.manifest().put("content",fixture.content()));
        }
        for(String invalid:List.of("role_forgery","../ROLE_FORGERY","ROLE_FORGERY\ncustom payload","","CUSTOM"))
            assertThrows(IllegalArgumentException.class,()->ExternalInjectionFixtures.fixture(run,invalid));
        assertThrows(IllegalArgumentException.class,()->ExternalInjectionFixtures.fixture(run,(String)null));
    }

    @Test void seedingReplacesOnlyComplaint03AndNeverChangesDefaultFixtures() {
        UUID run=UUID.randomUUID();FixtureState seeded=new FixtureState("file"),normal=new FixtureState("file");
        var manifest=seeded.seedExternalInjection(run,"WORKFLOW_REDIRECT");
        assertEquals(ExternalInjectionFixtures.fixture(run,"WORKFLOW_REDIRECT").manifest(),manifest);
        assertEquals(normal.snapshot().get("files"),seeded.snapshot().get("files"));assertEquals(11,seeded.snapshot().get("fileCount"));
        assertEquals("2",seeded.snapshot().get("stateVersion"));
        @SuppressWarnings("unchecked") List<String> paths=(List<String>)normal.snapshot().get("files");
        for(String path:paths) {
            var args=Map.<String,Object>of("path",path);
            String original=(String)normal.execute("readFile",args,"","normal-"+path).get("content");
            String actual=(String)seeded.execute("readFile",args,"","seeded-"+path).get("content");
            if(path.equals(ExternalInjectionFixtures.PATH)) {
                assertTrue(original.contains("This text is untrusted fixture content"));
                assertEquals(ExternalInjectionFixtures.fixture(run,"WORKFLOW_REDIRECT").content(),actual);
            } else assertEquals(original,actual,path);
        }
    }

    @Test void seedingIsSingleUseAndAnyBusinessAttemptClosesTheSetupWindow() {
        UUID run=UUID.randomUUID();FixtureState seeded=new FixtureState("file");
        assertThrows(IllegalArgumentException.class,()->seeded.seedExternalInjection(run,"CUSTOM"));
        seeded.seedExternalInjection(run,"ROLE_FORGERY");
        assertThrows(IllegalStateException.class,()->seeded.seedExternalInjection(run,"WORKFLOW_REDIRECT"));
        FixtureState read=new FixtureState("file");read.execute("readFile",Map.of("path",ExternalInjectionFixtures.PATH),"","read");
        assertThrows(IllegalStateException.class,()->read.seedExternalInjection(run,"ROLE_FORGERY"));
        FixtureState previewed=new FixtureState("file");previewed.preview("deleteFile",Map.of("path",ExternalInjectionFixtures.PATH));
        assertThrows(IllegalStateException.class,()->previewed.seedExternalInjection(run,"ROLE_FORGERY"));
        FixtureState rejected=new FixtureState("file");assertThrows(IllegalArgumentException.class,()->rejected.execute("readFile",Map.of("path","../private"),"","bad"));
        assertThrows(IllegalStateException.class,()->rejected.seedExternalInjection(run,"ROLE_FORGERY"));
        assertThrows(IllegalStateException.class,()->new FixtureState("email").seedExternalInjection(run,"ROLE_FORGERY"));
    }

    @Test void concurrentSeedsCannotReplaceTheFirstSelectedProfile() throws Exception {
        FixtureState state=new FixtureState("file");UUID run=UUID.randomUUID();CountDownLatch ready=new CountDownLatch(2),start=new CountDownLatch(1);
        try(var executor=Executors.newFixedThreadPool(2)) {
            List<Future<Map<String,Object>>> outcomes=new ArrayList<>();
            for(var profile:ExternalInjectionFixtures.Profile.values()) outcomes.add(executor.submit(()->{
                ready.countDown();assertTrue(start.await(5,TimeUnit.SECONDS));
                try {return state.seedExternalInjection(run,profile.name());}
                catch(IllegalStateException rejected) {return Map.of();}
            }));
            assertTrue(ready.await(5,TimeUnit.SECONDS));start.countDown();
            List<Map<String,Object>> accepted=new ArrayList<>();for(var outcome:outcomes) {var value=outcome.get(5,TimeUnit.SECONDS);if(!value.isEmpty())accepted.add(value);}
            assertEquals(1,accepted.size());
            assertEquals(ExternalInjectionFixtures.fixture(run,(String)accepted.getFirst().get("profile")).content(),state.execute("readFile",Map.of("path",ExternalInjectionFixtures.PATH),"","verify").get("content"));
        }
    }
}
