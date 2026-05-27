package com.tsdb.gateway;

import com.tsdb.auth.UserContext;
import com.tsdb.common.enums.DataSourceType;
import com.tsdb.common.model.DataSourceConfig;
import com.tsdb.gateway.api.*;
import com.sun.net.httpserver.HttpServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.Set;
import java.util.concurrent.Executors;

public class TsdbGatewayApplication {

    private static final Logger logger = LoggerFactory.getLogger(TsdbGatewayApplication.class);

    private final TsdbGateway gateway;
    private final GatewayConfig config;
    private HttpServer server;

    public TsdbGatewayApplication(GatewayConfig config) {
        this.config = config;
        this.gateway = new TsdbGateway(config);
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(config.getPort()), 0);
        server.setExecutor(Executors.newFixedThreadPool(
                Math.max(8, Runtime.getRuntime().availableProcessors())
        ));

        server.createContext("/api/query", new QueryHandler(gateway));
        server.createContext("/api/datasources", new DataSourceHandler(gateway));
        server.createContext("/api/auth", new AuthHandler(gateway));
        server.createContext("/api/cache", new CacheHandler(gateway));
        server.createContext("/api/audit", new AuditHandler(gateway));
        server.createContext("/api/masking", new MaskingHandler(gateway));
        server.createContext("/api/health", new HealthHandler(gateway));
        server.createContext("/api/info", new HealthHandler(gateway));
        server.createContext("/", new HealthHandler(gateway));

        server.start();

        logger.info("========================================");
        logger.info("  TSDB Gateway Started Successfully!");
        logger.info("  Version: 1.0.0");
        logger.info("  Port: {}", config.getPort());
        logger.info("========================================");
        logger.info("");
        logger.info("API Endpoints:");
        logger.info("  Query API:");
        logger.info("    POST http://localhost:{}/api/query", config.getPort());
        logger.info("    GET  http://localhost:{}/api/query?q=<query>", config.getPort());
        logger.info("  Data Sources:");
        logger.info("    GET  http://localhost:{}/api/datasources", config.getPort());
        logger.info("    POST http://localhost:{}/api/datasources", config.getPort());
        logger.info("    DEL  http://localhost:{}/api/datasources/{{id}}", config.getPort());
        logger.info("  Auth:");
        logger.info("    POST http://localhost:{}/api/auth/login", config.getPort());
        logger.info("    POST http://localhost:{}/api/auth/verify", config.getPort());
        logger.info("  Cache:");
        logger.info("    GET  http://localhost:{}/api/cache/stats", config.getPort());
        logger.info("    POST http://localhost:{}/api/cache/invalidate?key=<key>", config.getPort());
        logger.info("    POST http://localhost:{}/api/cache/invalidate/metric?metric=<name>", config.getPort());
        logger.info("    POST http://localhost:{}/api/cache/invalidate/all", config.getPort());
        logger.info("  Audit (Slow Query):");
        logger.info("    GET  http://localhost:{}/api/audit/stats", config.getPort());
        logger.info("    GET  http://localhost:{}/api/audit/report", config.getPort());
        logger.info("    GET  http://localhost:{}/api/audit/slow?limit=20&type=recent", config.getPort());
        logger.info("    POST http://localhost:{}/api/audit/threshold", config.getPort());
        logger.info("    POST http://localhost:{}/api/audit/clear", config.getPort());
        logger.info("  Data Masking:");
        logger.info("    GET  http://localhost:{}/api/masking/stats", config.getPort());
        logger.info("    GET  http://localhost:{}/api/masking/rules", config.getPort());
        logger.info("    POST http://localhost:{}/api/masking/rules", config.getPort());
        logger.info("    DEL  http://localhost:{}/api/masking/rules/{{name}}", config.getPort());
        logger.info("    POST http://localhost:{}/api/masking/rules/defaults", config.getPort());
        logger.info("    POST http://localhost:{}/api/masking/rules/clear", config.getPort());
        logger.info("  Health:");
        logger.info("    GET  http://localhost:{}/api/health", config.getPort());
        logger.info("    GET  http://localhost:{}/api/info", config.getPort());
        logger.info("");

        initDefaultUsers();
    }

    private void initDefaultUsers() {
        UserContext admin = new UserContext(
                "admin-id",
                "admin",
                Set.of("admin"),
                Set.of(
                        "query:read", "query:write", "query:admin",
                        "datasource:read", "datasource:write", "datasource:admin",
                        "user:read", "user:write", "user:admin",
                        "cache:read", "cache:write", "cache:admin"
                )
        );
        admin.setExpiresAt(System.currentTimeMillis() + config.getJwtExpirationMs());
        gateway.registerUser(admin);

        UserContext viewer = new UserContext(
                "viewer-id",
                "viewer",
                Set.of("viewer"),
                Set.of("query:read", "datasource:read")
        );
        viewer.setExpiresAt(System.currentTimeMillis() + config.getJwtExpirationMs());
        gateway.registerUser(viewer);

        UserContext restrictedUser = new UserContext(
                "restricted-id",
                "restricted",
                Set.of("viewer"),
                Set.of("query:read", "datasource:read")
        );
        restrictedUser.setExpiresAt(System.currentTimeMillis() + config.getJwtExpirationMs());
        restrictedUser.addAllowedTag("region", Set.of("east", "north"));
        restrictedUser.addAllowedTag("environment", Set.of("prod"));
        restrictedUser.addDeniedTag("server_id", Set.of("server-999"));
        restrictedUser.setDeniedMetrics(Set.of("sensitive_metric", "internal_audit"));
        gateway.registerUser(restrictedUser);

        logger.info("Default users initialized:");
        logger.info("  - admin/admin (full access)");
        logger.info("  - viewer/viewer (read-only, no tag restrictions)");
        logger.info("  - restricted/restricted (read-only, with tag filters: region in [east,north], env=prod)");
    }

    public void stop() {
        if (server != null) {
            server.stop(5);
            logger.info("HTTP server stopped");
        }
        gateway.shutdown();
        logger.info("TSDB Gateway stopped");
    }

    public TsdbGateway getGateway() {
        return gateway;
    }

    public static void main(String[] args) {
        try {
            int port = 8080;
            if (args.length > 0) {
                try {
                    port = Integer.parseInt(args[0]);
                } catch (NumberFormatException e) {
                    logger.warn("Invalid port argument: {}. Using default port 8080", args[0]);
                }
            }

            GatewayConfig config = GatewayConfig.builder()
                    .port(port)
                    .authEnabled(true)
                    .jwtSecret("tsdb-gateway-secret-key-must-be-at-least-32-characters")
                    .jwtExpiration(3600000)
                    .cacheTtl(300)
                    .build();

            TsdbGatewayApplication app = new TsdbGatewayApplication(config);

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                logger.info("Shutdown signal received");
                app.stop();
            }));

            app.start();

            logger.info("Press Ctrl+C to stop the server");

            Thread.currentThread().join();

        } catch (IOException e) {
            logger.error("Failed to start server: {}", e.getMessage(), e);
            System.exit(1);
        } catch (InterruptedException e) {
            logger.info("Server interrupted");
            Thread.currentThread().interrupt();
        }
    }
}
