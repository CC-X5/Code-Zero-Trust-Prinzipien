package de.hska.zerotrust.gateway.config;

import de.hska.zerotrust.gateway.filter.JwtAuthenticationFilter;
import de.hska.zerotrust.gateway.filter.AuditLoggingFilter;
import de.hska.zerotrust.gateway.filter.RateLimitingFilter;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Zentrale Route-Konfiguration des API Gateways.
 * 
 * Zero Trust Prinzipien:
 *   1. Verify Explicitly     → JwtAuthenticationFilter auf jeder Route
 *   2. Least Privilege       → Rollenbasierte Routen-Freigabe
 *   3. Assume Breach         → AuditLoggingFilter auf jeder Route
 */
@Configuration
public class GatewayRouteConfig {

    private final JwtAuthenticationFilter jwtFilter;
    private final AuditLoggingFilter auditFilter;
    private final RateLimitingFilter rateLimitFilter;

    public GatewayRouteConfig(JwtAuthenticationFilter jwtFilter,
                               AuditLoggingFilter auditFilter,
                               RateLimitingFilter rateLimitFilter) {
        this.jwtFilter = jwtFilter;
        this.auditFilter = auditFilter;
        this.rateLimitFilter = rateLimitFilter;
    }

    @Bean
    public RouteLocator customRouteLocator(RouteLocatorBuilder builder) {
        return builder.routes()
                
                // ── AUTH SERVICE (öffentlich zugänglich) ──────────────
                .route("auth-service", r -> r
                        .path("/api/auth/**")
                        .filters(f -> f
                                .filter(auditFilter.apply(new AuditLoggingFilter.Config()))
                                .filter(rateLimitFilter.apply(new RateLimitingFilter.Config()))
                        )
                        .uri("http://auth-service:8081"))

                // ── ORDER SERVICE (authentifiziert) ───────────────────
                .route("order-service", r -> r
                        .path("/api/orders/**")
                        .filters(f -> f
                                .filter(jwtFilter.apply(new JwtAuthenticationFilter.Config()))
                                .filter(auditFilter.apply(new AuditLoggingFilter.Config()))
                                .filter(rateLimitFilter.apply(new RateLimitingFilter.Config()))
                        )
                        .uri("http://order-service:8082"))

                // ── INVENTORY SERVICE (authentifiziert + Rolle ADMIN) ─
                .route("inventory-service", r -> r
                        .path("/api/inventory/**")
                        .filters(f -> f
                                .filter(jwtFilter.apply(
                                        new JwtAuthenticationFilter.Config("ROLE_ADMIN")))
                                .filter(auditFilter.apply(new AuditLoggingFilter.Config()))
                        )
                        .uri("http://inventory-service:8083"))

                .build();
    }
}
