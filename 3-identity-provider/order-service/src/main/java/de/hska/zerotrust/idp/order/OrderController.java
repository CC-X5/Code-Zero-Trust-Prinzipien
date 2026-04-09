package de.hska.zerotrust.idp.order;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Resource Server Controller - Validierung erfolgt durch Spring Security
 * gegen den Keycloak JWKS Endpoint (automatisch konfiguriert).
 * 
 * Vergleich mit API Gateway Ansatz:
 *   - API Gateway:    Validierung EINMAL am Gateway
 *   - IdP-Zentriert:  Validierung in JEDEM Service einzeln
 *   
 * Vorteil: Kein Single Point of Failure (Gateway)
 * Nachteil: Mehr Overhead (jeder Service macht JWKS-Lookup)
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    /**
     * Alle authentifizierten Benutzer können Orders sehen.
     * Token-Validierung erfolgt automatisch durch Spring Security.
     */
    @GetMapping
    public Map<String, Object> getOrders(@AuthenticationPrincipal Jwt jwt) {
        // JWT Claims direkt aus dem validierten Token lesen
        String userId = jwt.getSubject();
        String email = jwt.getClaimAsString("email");
        
        return Map.of(
            "user", userId,
            "email", email,
            "orders", java.util.List.of(
                Map.of("id", 1, "product", "Laptop"),
                Map.of("id", 2, "product", "Monitor")
            )
        );
    }

    /**
     * Nur Benutzer mit ADMIN-Rolle dürfen Orders erstellen.
     * @PreAuthorize wird durch den KeycloakRoleConverter unterstützt.
     */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> createOrder(
            @RequestBody Map<String, Object> order,
            @AuthenticationPrincipal Jwt jwt) {
        
        return Map.of(
            "status", "created",
            "createdBy", jwt.getSubject(),
            "order", order
        );
    }

    /**
     * Feingranulare Autorisierung: Nur der Besitzer darf seine Order sehen.
     * SpEL-Expression prüft ob JWT-Subject == Path-Variable userId.
     */
    @GetMapping("/user/{userId}")
    @PreAuthorize("#userId == authentication.name or hasRole('ADMIN')")
    public Map<String, Object> getUserOrders(
            @PathVariable String userId,
            @AuthenticationPrincipal Jwt jwt) {
        
        return Map.of(
            "requestedUser", userId,
            "authenticatedAs", jwt.getSubject(),
            "orders", java.util.List.of()
        );
    }
}
