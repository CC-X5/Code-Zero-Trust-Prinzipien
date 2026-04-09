package de.hska.zerotrust.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Map;

/**
 * ============================================================================
 * AUDIT LOGGING FILTER - "Assume Breach" Prinzip
 * ============================================================================
 * 
 * NIST SP 800-207 Tenet: "The enterprise monitors and measures the integrity
 * and security posture of all owned and associated assets."
 * 
 * Jeder Request wird protokolliert:
 *   - Wer (User-ID, IP)
 *   - Was (Method, Path)
 *   - Wann (Timestamp)
 *   - Ergebnis (Status Code, Latenz)
 * 
 * Dies ermöglicht:
 *   - Anomalie-Erkennung
 *   - Forensische Analyse nach Sicherheitsvorfällen
 *   - Compliance-Nachweis (NIST 800-207)
 */
@Component
public class AuditLoggingFilter 
        extends AbstractGatewayFilterFactory<AuditLoggingFilter.Config> {

    private static final Logger auditLog = LoggerFactory.getLogger("AUDIT");
    private final ObjectMapper objectMapper = new ObjectMapper();

    public AuditLoggingFilter() {
        super(Config.class);
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            ServerHttpRequest request = exchange.getRequest();
            long startTime = System.currentTimeMillis();

            // Request-Daten sammeln
            String userId = request.getHeaders().getFirst("X-User-Id");
            String clientIp = request.getRemoteAddress() != null 
                    ? request.getRemoteAddress().getAddress().getHostAddress() 
                    : "unknown";
            String method = request.getMethod().name();
            String path = request.getPath().value();
            String userAgent = request.getHeaders().getFirst("User-Agent");

            return chain.filter(exchange).then(Mono.fromRunnable(() -> {
                long duration = System.currentTimeMillis() - startTime;
                int statusCode = exchange.getResponse().getStatusCode() != null
                        ? exchange.getResponse().getStatusCode().value()
                        : 0;

                // Strukturiertes Audit-Log (JSON für ELK/Splunk)
                try {
                    Map<String, Object> auditEntry = Map.of(
                            "timestamp", Instant.now().toString(),
                            "userId", userId != null ? userId : "anonymous",
                            "clientIp", clientIp,
                            "method", method,
                            "path", path,
                            "statusCode", statusCode,
                            "durationMs", duration,
                            "userAgent", userAgent != null ? userAgent : "unknown",
                            "gatewayId", System.getenv().getOrDefault(
                                    "HOSTNAME", "gateway-unknown")
                    );

                    auditLog.info(objectMapper.writeValueAsString(auditEntry));

                    // Anomalie-Detection: Ungewöhnlich langsame Requests
                    if (duration > 5000) {
                        auditLog.warn("SLOW_REQUEST: {} {} took {}ms for user {}",
                                method, path, duration, userId);
                    }

                    // Anomalie-Detection: Viele 401/403 Fehler
                    if (statusCode == 401 || statusCode == 403) {
                        auditLog.warn("ACCESS_DENIED: {} {} from {} (user: {})",
                                method, path, clientIp, userId);
                    }

                } catch (Exception e) {
                    auditLog.error("Failed to write audit log", e);
                }
            }));
        };
    }

    public static class Config {
        // Konfigurierbar: Log-Level, Filter-Pattern, etc.
    }
}
