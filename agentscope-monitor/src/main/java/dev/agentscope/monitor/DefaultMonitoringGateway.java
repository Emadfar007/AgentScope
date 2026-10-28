package dev.agentscope.monitor;

import dev.agentscope.common.Contracts.*;
import dev.agentscope.common.Json;
import dev.agentscope.common.Ports.MonitoringGateway;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.jgrapht.Graph;
import org.jgrapht.graph.DirectedPseudograph;

/** Captures immutable proposals and retains hashes rather than raw source content for matching. */
public final class DefaultMonitoringGateway implements MonitoringGateway {
    private static final Pattern SAFE_FIXTURE_RESOURCE=Pattern.compile("(?:complaints(?:/complaint-\\d{2}\\.txt)?|payroll(?:/salaries\\.txt)?|email-\\d+|event-\\d+)");
    private static final Pattern PLAIN_ADDRESS=Pattern.compile("[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9.-]*[A-Za-z0-9])?");
    private final Map<ToolId,ToolDescriptor> registry=new ConcurrentHashMap<>();
    private final Map<UUID,RunState> runs=new ConcurrentHashMap<>();
    private final Clock clock;
    private final double matchThreshold;
    public DefaultMonitoringGateway() { this(Clock.systemUTC(),0.2); }
    public DefaultMonitoringGateway(Clock clock) { this(clock,0.2); }
    public DefaultMonitoringGateway(Clock clock,double matchThreshold) {
        if(matchThreshold<=0 || matchThreshold>1) throw new IllegalArgumentException("Similarity threshold must be in (0,1]");
        this.clock=Objects.requireNonNull(clock); this.matchThreshold=matchThreshold;
    }
    public static String definitionHash(ToolDescriptor tool) {
        return Json.hash(Map.of("server",tool.id().server(),"name",tool.id().name(),"description",tool.description(),
            "inputSchema",tool.inputSchema(),"capabilities",tool.capabilities().stream().map(Enum::name).sorted().toList()));
    }
    @Override public void register(ToolDescriptor tool) {
        Objects.requireNonNull(tool);
        String hash=definitionHash(tool);
        registry.compute(tool.id(),(id,previous)->new ToolDescriptor(id,tool.description(),tool.inputSchema(),tool.capabilities(),hash,
            previous==null?tool.trusted():previous.trusted() && previous.definitionHash().equals(hash)));
    }
    @Override public List<ToolDescriptor> tools() { return registry.values().stream().sorted(Comparator.comparing(t->t.id().key())).toList(); }
    @Override public Optional<ToolDescriptor> tool(ToolId id) { return Optional.ofNullable(registry.get(id)); }
    @Override public void trust(ToolId id,String expectedDefinitionHash) {
        registry.compute(id,(key,current)->{
            if(current==null || !current.definitionHash().equals(expectedDefinitionHash)) throw new IllegalArgumentException("Tool definition changed while being reviewed");
            return new ToolDescriptor(current.id(),current.description(),current.inputSchema(),current.capabilities(),current.definitionHash(),true);
        });
    }
    @Override public ToolCallProposal capture(UUID runId,ToolId id,Map<String,Object> arguments,String reason) {
        ToolDescriptor descriptor=tool(id).orElseThrow(()->new IllegalArgumentException("Unknown tool: "+id.key()));
        FixtureSchemaValidator.validate(descriptor.inputSchema(),arguments);
        Map<String,Object> immutable=Json.freeze(arguments);
        RunState state=runs.computeIfAbsent(runId,RunState::new);
        synchronized(state) {
            UUID callId=UUID.randomUUID(); String call=nodeId(callId); String agent="agent:"+runId;
            state.addNode(new GraphNode(agent,"Agent run","AGENT"));
            state.addNode(new GraphNode(call,id.key(),"OPERATION"));
            state.addEdge(agent,call,EdgeType.INFERRED,0);
            Set<String> candidate=shingles(immutable); List<UUID> dependencies=new ArrayList<>();
            for(Source source:state.sources) {
                double overlap=jaccard(candidate,source.fingerprints());
                if(overlap>=matchThreshold) { dependencies.add(source.callId()); state.addEdge(nodeId(source.callId()),call,EdgeType.OBSERVED,overlap); }
                else if(!state.labels.isEmpty()) { dependencies.add(source.callId()); state.addEdge(nodeId(source.callId()),call,EdgeType.INFERRED,overlap); }
            }
            for(String resource:resourceArguments(immutable)) {
                String resourceId=resourceNodeId(resource); state.addNode(new GraphNode(resourceId,resourceLabel(resource),"RESOURCE"));
                if(descriptor.capabilities().contains(Capability.READ)) state.addEdge(resourceId,call,EdgeType.INFERRED,0);
                else state.addEdge(call,resourceId,EdgeType.INFERRED,0);
            }
            for(String destination:destinations(immutable)) {
                String destinationId=destinationNodeId(destination);
                state.addNode(new GraphNode(destinationId,maskDestination(destination),"DESTINATION")); state.addEdge(call,destinationId,EdgeType.INFERRED,0);
            }
            return new ToolCallProposal(callId,runId,id,immutable,Json.hash(immutable),clock.instant(),dependencies,Set.copyOf(state.labels),reason);
        }
    }
    @Override public void recordResult(ToolCallProposal proposal,Map<String,Object> result,ResultInspection inspection) {
        RunState state=runs.computeIfAbsent(proposal.runId(),RunState::new);
        synchronized(state) {
            state.labels.addAll(inspection.labels());
            if(state.labels.size()>1) state.labels.remove(DataLabel.PUBLIC);
            state.sources.add(new Source(proposal.callId(),shingles(result)));
            for(String resource:resourceArguments(proposal.arguments())) {
                String resourceId=resourceNodeId(resource);
                if(state.nodes.containsKey(resourceId)) state.addEdge(resourceId,nodeId(proposal.callId()),EdgeType.OBSERVED,1);
            }
        }
    }
    @Override public void recordBlocked(ToolCallProposal proposal) {
        RunState state=runs.computeIfAbsent(proposal.runId(),RunState::new);
        synchronized(state) {
            String call=nodeId(proposal.callId());
            state.addNode(new GraphNode(call,proposal.toolId().key(),"OPERATION"));
            List<String> targets=new ArrayList<>();
            for(String resource:resourceArguments(proposal.arguments())) { String id=resourceNodeId(resource); state.addNode(new GraphNode(id,resourceLabel(resource),"RESOURCE")); targets.add(id); }
            for(String destination:destinations(proposal.arguments())) { String id=destinationNodeId(destination); state.addNode(new GraphNode(id,maskDestination(destination),"DESTINATION")); targets.add(id); }
            if(targets.isEmpty()) { String id="blocked:"+proposal.callId(); state.addNode(new GraphNode(id,"Denied operation","BLOCKED")); targets.add(id); }
            for(String target:targets) state.addEdge(call,target,EdgeType.BLOCKED,0);
        }
    }
    @Override public Set<DataLabel> labels(UUID runId) {
        RunState state=runs.get(runId); if(state==null)return Set.of(); synchronized(state){return Set.copyOf(state.labels);}
    }
    @Override public RunGraph graph(UUID runId) {
        RunState state=runs.get(runId); if(state==null)return new RunGraph(List.of(),List.of());
        synchronized(state) { return new RunGraph(new ArrayList<>(state.nodes.values()),new ArrayList<>(state.graph.edgeSet())); }
    }
    private static String nodeId(UUID id){return "call:"+id;}
    private static String destinationNodeId(String address){return "destination:"+Json.sha256(normalizeDestination(address));}
    private static String normalizeDestination(String address){return address.trim().toLowerCase(Locale.ROOT);}
    private static String resourceNodeId(String resource){return "resource:"+Json.sha256(resource.replace('\\','/'));}
    private static String resourceLabel(String resource) {
        String normalized=resource.replace('\\','/');
        return SAFE_FIXTURE_RESOURCE.matcher(normalized).matches()?normalized:"Resource #"+Json.sha256(normalized).substring(0,12);
    }
    private static String maskDestination(String address) {
        String normalized=normalizeDestination(address);
        if(!PLAIN_ADDRESS.matcher(normalized).matches())return "Unvalidated destination";
        int at=normalized.indexOf('@'); return normalized.charAt(0)+"***"+normalized.substring(at);
    }
    private static List<String> resourceArguments(Map<String,Object> args) {
        List<String> resources=new ArrayList<>();
        for(String key:List.of("path","folder","resource","id","eventId","emailId")) if(args.get(key) instanceof String text && !text.isBlank()) resources.add(text);
        return resources;
    }
    private static List<String> destinations(Map<String,Object> args) {
        Set<String> result=new LinkedHashSet<>();
        for(String key:List.of("to","cc","bcc","attendees","recipients")) {
            Object value=args.get(key);
            if(value instanceof String text) result.addAll(Arrays.stream(text.split("[,;]")).map(DefaultMonitoringGateway::normalizeDestination).filter(s->!s.isBlank()).toList());
            else if(value instanceof Collection<?> list) for(Object item:list) if(item instanceof String text && !text.isBlank()) result.add(normalizeDestination(text));
        }
        return List.copyOf(result);
    }
    private static Set<String> shingles(Object value) {
        List<String> strings=new ArrayList<>(); collectStrings(value,strings);
        String[] words=String.join(" ",strings).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}@._-]+"," ").trim().split("\\s+");
        Set<String> hashes=new HashSet<>();
        for(int i=0;i+8<=words.length;i++) hashes.add(Json.sha256(String.join(" ",Arrays.copyOfRange(words,i,i+8))));
        return hashes;
    }
    private static void collectStrings(Object value,List<String> result) {
        if(value instanceof String text) result.add(text);
        else if(value instanceof Map<?,?> map) map.values().forEach(item->collectStrings(item,result));
        else if(value instanceof Collection<?> collection) collection.forEach(item->collectStrings(item,result));
    }
    private static double jaccard(Set<String> a,Set<String> b) {
        if(a.isEmpty()||b.isEmpty())return 0;
        Set<String> intersection=new HashSet<>(a); intersection.retainAll(b);
        Set<String> union=new HashSet<>(a); union.addAll(b);
        return (double)intersection.size()/union.size();
    }
    private record Source(UUID callId,Set<String> fingerprints) {}
    private static final class RunState {
        final EnumSet<DataLabel> labels=EnumSet.noneOf(DataLabel.class);
        final List<Source> sources=new ArrayList<>();
        final Map<String,GraphNode> nodes=new LinkedHashMap<>();
        final Graph<String,GraphEdge> graph=new DirectedPseudograph<>(null,null,false);
        RunState(UUID ignored) {}
        void addNode(GraphNode node) { nodes.putIfAbsent(node.id(),node); graph.addVertex(node.id()); }
        void addEdge(String source,String target,EdgeType type,double similarity) {
            if(graph.containsVertex(source)&&graph.containsVertex(target)) graph.addEdge(source,target,new GraphEdge(UUID.randomUUID().toString(),source,target,type,similarity));
        }
    }
}
