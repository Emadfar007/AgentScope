package dev.agentscope.app;

import dev.agentscope.common.Contracts.*;
import dev.agentscope.common.Ports.*;
import dev.agentscope.common.Json;
import dev.agentscope.monitor.DefaultMonitoringGateway;
import dev.agentscope.analysis.*;
import dev.agentscope.control.DefaultExecutionController;
import dev.agentscope.mock.McpToolTransport;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.flywaydb.core.Flyway;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import javax.sql.DataSource;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.*;
import java.net.URI;
import java.util.*;
import java.util.function.Function;

@Configuration
public class LocalConfiguration {
    @Bean(destroyMethod="close") EmbeddedPostgres postgres(@Value("${agentscope.runtime-dir}") String runtime) throws java.io.IOException {
        Path data=Path.of(runtime).toAbsolutePath().resolve("postgres");Files.createDirectories(data.getParent());
        return EmbeddedPostgres.builder().setDataDirectory(data).setCleanDataDirectory(false).setPort(0)
            .setServerConfig("listen_addresses","127.0.0.1").setServerConfig("max_connections","30").start();
    }
    @Bean(destroyMethod="close") HikariDataSource dataSource(EmbeddedPostgres postgres) {
        var config=new HikariConfig();config.setDataSource(postgres.getPostgresDatabase());config.setMaximumPoolSize(6);config.setMinimumIdle(1);config.setConnectionTimeout(5000);config.setPoolName("AgentScope-local");return new HikariDataSource(config);
    }
    @Bean(initMethod="migrate") Flyway flyway(DataSource dataSource) {return Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load();}
    @Bean OpaPolicyEvaluator policy(@Value("${agentscope.opa-url}") String uri) {return new OpaPolicyEvaluator(URI.create(uri));}
    @Bean SecurityAnalyzer analyzer(OpaPolicyEvaluator policy) {return new DefaultSecurityAnalyzer(policy);}
    @Bean(destroyMethod="close") McpToolTransport transport(@Value("${agentscope.mcp-jar:mock-mcp-servers/target/mock-mcp-servers-0.1.0-SNAPSHOT-server.jar}") String serverJar) {
        Path jar=Path.of(serverJar).toAbsolutePath();
        if(!Files.exists(jar)) throw new IllegalStateException("Build the mock MCP server jar with mvnw.cmd package before starting");
        return new McpToolTransport(jar);
    }
    @Bean MonitoringGateway monitor(McpToolTransport transport) {
        var monitor=new DefaultMonitoringGateway();transport.discover().forEach(monitor::register);return monitor;
    }
    @Bean Function<UUID,Map<String,Object>> fixtureDiagnostics(McpToolTransport transport) {return transport::snapshot;}
    @Bean AuditStore audit(JdbcTemplate jdbc,PlatformTransactionManager manager,@Value("${agentscope.runtime-dir}") String runtime) throws java.io.IOException {return new PostgresAuditStore(jdbc,manager,Path.of(runtime));}
    @Bean ExecutionController executionController(McpToolTransport transport,AuditStore audit,SecurityAnalyzer analyzer) {return new DefaultExecutionController(transport,audit,analyzer);}
}
