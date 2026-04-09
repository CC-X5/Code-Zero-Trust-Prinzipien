package de.hska.zerotrust.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * ============================================================================
 * ARCHITEKTUR 2: API GATEWAY ZENTRIERT (Spring Cloud Gateway + JWT)
 * ============================================================================
 * 
 * KERNPRINZIP: Das API Gateway ist der zentrale Enforcement Point.
 * Jeder Request wird am Gateway authentifiziert und autorisiert,
 * bevor er an Backend-Services weitergeleitet wird.
 * 
 * Architektur:
 *   [Client] → [API Gateway] → [Auth Service] → [Business Services]
 *                   ↓
 *            JWT Validation
 *            Rate Limiting
 *            Audit Logging
 * 
 * Vorteile:
 *   - Zentrale Security-Kontrolle
 *   - Einfachere Implementierung als Service Mesh
 *   - Ideal für Spring Boot Ökosystem
 *   - Gut messbar für akademische Evaluierung
 */
@SpringBootApplication
public class ApiGatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
