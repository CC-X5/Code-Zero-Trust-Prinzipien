package de.hska.zerotrust.idp.order;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * ============================================================================
 * ARCHITEKTUR 3: IDENTITY PROVIDER ZENTRIERT (Keycloak + OAuth2/OIDC)
 * ============================================================================
 * 
 * KERNPRINZIP: Ein externer Identity Provider (Keycloak) verwaltet
 * alle Identitäten zentral. Jeder Service fungiert als OAuth2 Resource
 * Server und validiert Tokens gegen den IdP.
 * 
 * Architektur:
 *   [Client] → [Keycloak] → Token
 *   [Client] → [Resource Server] + Bearer Token
 *   [Resource Server] → [Keycloak JWKS] → Validierung
 * 
 * Unterschied zu Architektur 2 (API Gateway):
 *   - Kein zentrales Gateway nötig
 *   - JEDER Service validiert Tokens selbst
 *   - Standardisiert über OAuth 2.0 / OIDC
 *   - IdP ist die "Single Source of Truth" für Identitäten
 * 
 * application.yml:
 *   spring.security.oauth2.resourceserver.jwt:
 *     issuer-uri: http://keycloak:8080/realms/zero-trust
 *     jwk-set-uri: http://keycloak:8080/realms/zero-trust/protocol/openid-connect/certs
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity   // Ermöglicht @PreAuthorize auf Methoden-Ebene
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            // ── Stateless Session (Zero Trust: kein Server-State) ──
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            
            // ── CSRF deaktiviert (stateless JWT-Auth) ─────────────
            .csrf(csrf -> csrf.disable())
            
            // ── Autorisierungsregeln ──────────────────────────────
            .authorizeHttpRequests(auth -> auth
                // Öffentliche Endpunkte
                .requestMatchers("/actuator/health", "/api/public/**").permitAll()
                // Admin-Endpunkte
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                // Alle anderen Endpunkte: authentifiziert
                .anyRequest().authenticated()
            )
            
            // ── OAuth2 Resource Server mit JWT ────────────────────
            // Spring Security lädt automatisch den JWKS vom Keycloak
            // und validiert Signatur + Expiration + Issuer
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt
                    .jwtAuthenticationConverter(jwtAuthenticationConverter())
                )
            );

        return http.build();
    }

    /**
     * Konvertiert Keycloak-Rollen aus dem JWT in Spring Security Authorities.
     * 
     * Keycloak speichert Rollen verschachtelt:
     *   { "realm_access": { "roles": ["ADMIN", "USER"] } }
     * 
     * Spring Security erwartet: ROLE_ADMIN, ROLE_USER
     */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());
        return converter;
    }

    /**
     * Custom Converter für Keycloak Realm-Rollen → Spring Security Authorities.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.addAllowedOrigin("*");
        config.addAllowedMethod("*");
        config.addAllowedHeader("*");
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    static class KeycloakRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {
        
        @Override
        @SuppressWarnings("unchecked")
        public Collection<GrantedAuthority> convert(Jwt jwt) {
            // Keycloak realm_access.roles extrahieren
            Map<String, Object> realmAccess = jwt.getClaim("realm_access");
            if (realmAccess == null || !realmAccess.containsKey("roles")) {
                return List.of();
            }

            List<String> roles = (List<String>) realmAccess.get("roles");
            
            return roles.stream()
                    .map(role -> "ROLE_" + role.toUpperCase())
                    .map(SimpleGrantedAuthority::new)
                    .collect(Collectors.toList());
        }
    }
}
