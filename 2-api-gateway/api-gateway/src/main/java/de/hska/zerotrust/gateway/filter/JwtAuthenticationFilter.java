package de.hska.zerotrust.gateway.filter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * ============================================================================
 * JWT AUTHENTICATION FILTER - Zentraler Zero Trust Enforcement Point
 * ============================================================================
 * 
 * Implementiert das Zero Trust Prinzip "Verify Explicitly":
 *   - Jeder Request wird authentifiziert (JWT Signatur-Prüfung)
 *   - Token-Lifetime wird geprüft (15 Min, konfigurierbar)
 *   - Rollen werden gegen die Route geprüft (Least Privilege)
 *   - Validierte Claims werden als Header an Backend-Services propagiert
 * 
 * Ablauf:
 *   1. Authorization Header extrahieren
 *   2. JWT Signatur validieren (HMAC-SHA256)
 *   3. Expiration prüfen (kontinuierliche Verifikation)
 *   4. Rollen prüfen (falls Route eine Rolle erfordert)
 *   5. Claims als Header an Downstream-Service weiterleiten
 */
@Component
public class JwtAuthenticationFilter 
        extends AbstractGatewayFilterFactory<JwtAuthenticationFilter.Config> {

    @Value("${jwt.secret}")
    private String jwtSecret;

    public JwtAuthenticationFilter() {
        super(Config.class);
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            ServerHttpRequest request = exchange.getRequest();

            // ── Schritt 1: Authorization Header prüfen ───────────
            String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                return onError(exchange, "Missing or invalid Authorization header",
                        HttpStatus.UNAUTHORIZED);
            }

            String token = authHeader.substring(7);

            try {
                // ── Schritt 2 & 3: JWT validieren (Signatur + Expiration) ──
                SecretKey key = Keys.hmacShaKeyFor(
                        jwtSecret.getBytes(StandardCharsets.UTF_8));
                
                Claims claims = Jwts.parserBuilder()
                        .setSigningKey(key)
                        .build()
                        .parseClaimsJws(token)
                        .getBody();

                String userId = claims.getSubject();
                String email = claims.get("email", String.class);
                
                @SuppressWarnings("unchecked")
                List<String> roles = claims.get("roles", List.class);

                // ── Schritt 4: Rollenbasierte Autorisierung ──────────
                if (config.getRequiredRole() != null && !roles.contains(config.getRequiredRole())) {
                    return onError(exchange, 
                            "Insufficient permissions. Required: " + config.getRequiredRole(),
                            HttpStatus.FORBIDDEN);
                }

                // ── Schritt 5: Claims als Header an Backend propagieren ──
                // Backend-Services vertrauen diesen Headern, weil sie
                // nur vom Gateway gesetzt werden (internes Netzwerk)
                ServerHttpRequest modifiedRequest = request.mutate()
                        .header("X-User-Id", userId)
                        .header("X-User-Email", email)
                        .header("X-User-Roles", String.join(",", roles))
                        .header("X-Gateway-Validated", "true")
                        .build();

                return chain.filter(exchange.mutate().request(modifiedRequest).build());

            } catch (io.jsonwebtoken.ExpiredJwtException e) {
                return onError(exchange, "Token expired - re-authentication required",
                        HttpStatus.UNAUTHORIZED);
            } catch (io.jsonwebtoken.JwtException e) {
                return onError(exchange, "Invalid token: " + e.getMessage(),
                        HttpStatus.UNAUTHORIZED);
            }
        };
    }

    private Mono<Void> onError(ServerWebExchange exchange, String message, HttpStatus status) {
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().add("Content-Type", "application/json");
        String body = """
                {"error": "%s", "status": %d}
                """.formatted(message, status.value());
        return exchange.getResponse().writeWith(
                Mono.just(exchange.getResponse()
                        .bufferFactory()
                        .wrap(body.getBytes(StandardCharsets.UTF_8))));
    }

    // ── Filter-Konfiguration ─────────────────────────────────────
    public static class Config {
        private String requiredRole;

        public Config() {}

        public Config(String requiredRole) {
            this.requiredRole = requiredRole;
        }

        public String getRequiredRole() {
            return requiredRole;
        }

        public void setRequiredRole(String requiredRole) {
            this.requiredRole = requiredRole;
        }
    }
}
