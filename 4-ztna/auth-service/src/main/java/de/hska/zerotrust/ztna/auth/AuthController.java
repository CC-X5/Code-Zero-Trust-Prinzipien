package de.hska.zerotrust.ztna.auth;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * ============================================================================
 * AUTH SERVICE - Token-Ausstellung für den API Gateway Ansatz
 * ============================================================================
 * 
 * Verantwortlichkeiten:
 *   - Benutzer-Authentifizierung (Username/Password)
 *   - JWT-Ausstellung mit 15 Minuten Lifetime
 *   - Refresh-Token-Verwaltung
 * 
 * Zero Trust Aspekte:
 *   - Kurze Token-Lifetime (15 Min) → Kontinuierliche Re-Authentifizierung
 *   - Signed Tokens → Integritätsprüfung am Gateway
 *   - Rollen im Token → Least Privilege Enforcement
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.expiration-ms:900000}")  // Default: 15 Minuten
    private long jwtExpirationMs;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    // ── LOGIN ENDPOINT ───────────────────────────────────────────
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request) {
        
        // In Produktion: User aus Datenbank laden
        // Optional<User> user = userRepository.findByUsername(request.getUsername());
        
        // Beispiel-Validierung (in Produktion: DB-Lookup + Password-Hash-Vergleich)
        if (!isValidCredentials(request.username(), request.password())) {
            return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of(
                            "error", "Invalid credentials",
                            "timestamp", new Date()
                    ));
        }

        // JWT erstellen
        List<String> roles = "admin".equals(request.username())
                ? List.of("ROLE_USER", "ROLE_ADMIN")
                : List.of("ROLE_USER");
        String accessToken = generateAccessToken(
                request.username(),
                "user@example.de",
                roles
        );

        String refreshToken = generateRefreshToken(request.username());

        return ResponseEntity.ok(new TokenResponse(
                accessToken,
                refreshToken,
                jwtExpirationMs / 1000,  // Seconds
                "Bearer"
        ));
    }

    // ── REFRESH ENDPOINT ─────────────────────────────────────────
    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@RequestBody RefreshRequest request) {
        try {
            SecretKey key = Keys.hmacShaKeyFor(
                    jwtSecret.getBytes(StandardCharsets.UTF_8));
            
            // Refresh Token validieren
            var claims = Jwts.parserBuilder()
                    .setSigningKey(key)
                    .build()
                    .parseClaimsJws(request.refreshToken())
                    .getBody();

            if (!"refresh".equals(claims.get("type"))) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("error", "Invalid refresh token"));
            }

            // Neues Access Token ausstellen
            String newAccessToken = generateAccessToken(
                    claims.getSubject(),
                    claims.get("email", String.class),
                    List.of("ROLE_USER")  // In Produktion: Rollen aus DB laden
            );

            return ResponseEntity.ok(Map.of(
                    "accessToken", newAccessToken,
                    "expiresIn", jwtExpirationMs / 1000
            ));

        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid or expired refresh token"));
        }
    }

    // ── TOKEN GENERATION ─────────────────────────────────────────
    private String generateAccessToken(String username, String email, List<String> roles) {
        SecretKey key = Keys.hmacShaKeyFor(
                jwtSecret.getBytes(StandardCharsets.UTF_8));
        
        Date now = new Date();
        Date expiration = new Date(now.getTime() + jwtExpirationMs);

        return Jwts.builder()
                .setSubject(username)
                .claim("email", email)
                .claim("roles", roles)
                .claim("type", "access")
                .setIssuedAt(now)
                .setExpiration(expiration)            // 15 Min Lifetime!
                .setIssuer("zero-trust-auth-service")
                .setId(UUID.randomUUID().toString())  // Unique Token ID für Audit
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }

    private String generateRefreshToken(String username) {
        SecretKey key = Keys.hmacShaKeyFor(
                jwtSecret.getBytes(StandardCharsets.UTF_8));
        
        return Jwts.builder()
                .setSubject(username)
                .claim("type", "refresh")
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 86400000)) // 24h
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }

    private boolean isValidCredentials(String username, String password) {
        // Placeholder - in Produktion: UserRepository + BCrypt
        return "admin".equals(username) && "password".equals(password);
    }

    // ── DTOs ─────────────────────────────────────────────────────
    public record LoginRequest(String username, String password) {}
    public record RefreshRequest(String refreshToken) {}
    public record TokenResponse(String accessToken, String refreshToken, 
                                 long expiresIn, String tokenType) {}
}
