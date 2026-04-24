package de.hska.zerotrust.ztna.order;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalTime;
import java.util.Map;
import java.util.Set;

/**
 * ============================================================================
 * ARCHITEKTUR 4: ZERO TRUST NETWORK ARCHITECTURE (ZTNA)
 * ============================================================================
 * 
 * KERNPRINZIP: Context-Aware Access Control.
 * Zugriffsentscheidungen basieren nicht nur auf Identität (wer),
 * sondern auch auf Kontext (woher, wann, welches Gerät, welches Risiko).
 * 
 * Architektur:
 *   [Client + Agent] → [ZTNA Gateway] → [Policy Engine] → [Services]
 *                                              ↑
 *                                    Context: Device, Geo, Time, Risk
 * 
 * HINWEIS: In der Praxis wird ZTNA durch kommerzielle Produkte umgesetzt
 * (Zscaler, Palo Alto Prisma, Google BeyondCorp). Diese Klasse zeigt
 * das KONZEPT einer Policy Engine als Spring-Filter-Implementierung.
 * 
 * Unterschied zu API Gateway:
 *   - API Gateway: Prüft WER zugreift (Identität + Rolle)
 *   - ZTNA:        Prüft WER + WOHER + WANN + WIE (Kontext)
 */
@Component
public class ContextAwarePolicyFilter extends OncePerRequestFilter {

    // ── Konfigurierbare Policy-Regeln ────────────────────────────
    private static final Set<String> BLOCKED_COUNTRIES = Set.of("XX", "YY");
    private static final Set<String> TRUSTED_NETWORKS = Set.of("10.0.0.0/8", "172.16.0.0/12");
    private static final int RISK_THRESHOLD = 70;  // 0-100 Scale

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                     HttpServletResponse response,
                                     FilterChain filterChain) 
            throws ServletException, IOException {

        // ── 1. Device Context sammeln ────────────────────────────
        DeviceContext device = assessDevice(request);
        
        // ── 2. Network Context sammeln ───────────────────────────
        NetworkContext network = assessNetwork(request);
        
        // ── 3. Temporal Context ──────────────────────────────────
        TemporalContext temporal = assessTemporal();
        
        // ── 4. Risk Score berechnen ──────────────────────────────
        int riskScore = calculateRiskScore(device, network, temporal);

        // ── 5. Policy Decision ───────────────────────────────────
        PolicyDecision decision = evaluatePolicy(riskScore, device, network, temporal);

        if (decision == PolicyDecision.DENY) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json");
            response.getWriter().write("""
                {
                    "error": "Access denied by ZTNA policy",
                    "riskScore": %d,
                    "reason": "Context-based policy violation"
                }
                """.formatted(riskScore));
            return;
        }

        if (decision == PolicyDecision.MFA_REQUIRED) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("""
                {
                    "error": "Step-up authentication required",
                    "riskScore": %d,
                    "action": "MFA_CHALLENGE"
                }
                """.formatted(riskScore));
            return;
        }

        // Risk Score als Header für nachgelagerte Services
        request.setAttribute("X-Risk-Score", riskScore);
        request.setAttribute("X-Policy-Decision", decision.name());
        
        filterChain.doFilter(request, response);
    }

    // ── DEVICE POSTURE ASSESSMENT ────────────────────────────────
    private DeviceContext assessDevice(HttpServletRequest request) {
        String userAgent = request.getHeader("User-Agent");
        // In Produktion: Device Agent meldet OS-Version, Antivirus-Status,
        // Patch-Level, Disk-Encryption, etc.
        String deviceId = request.getHeader("X-Device-Id");
        String osVersion = request.getHeader("X-Device-OS-Version");
        boolean isManaged = "true".equals(request.getHeader("X-Device-Managed"));

        return new DeviceContext(deviceId, userAgent, osVersion, isManaged);
    }

    // ── NETWORK CONTEXT ──────────────────────────────────────────
    private NetworkContext assessNetwork(HttpServletRequest request) {
        String clientIp = request.getRemoteAddr();
        String geoCountry = request.getHeader("X-Geo-Country");  // Vom Load Balancer
        boolean isTrustedNetwork = TRUSTED_NETWORKS.stream()
                .anyMatch(cidr -> isInSubnet(clientIp, cidr));
        boolean isVpn = "true".equals(request.getHeader("X-Is-VPN"));

        return new NetworkContext(clientIp, geoCountry, isTrustedNetwork, isVpn);
    }

    // ── TEMPORAL CONTEXT ─────────────────────────────────────────
    private TemporalContext assessTemporal() {
        LocalTime now = LocalTime.now();
        boolean isBusinessHours = now.isAfter(LocalTime.of(7, 0)) 
                && now.isBefore(LocalTime.of(20, 0));
        boolean isWeekend = java.time.LocalDate.now().getDayOfWeek().getValue() > 5;

        return new TemporalContext(isBusinessHours, isWeekend);
    }

    // ── RISK SCORE BERECHNUNG ────────────────────────────────────
    /**
     * Berechnet einen Risk Score von 0 (sicher) bis 100 (hohes Risiko).
     * Verschiedene Kontextfaktoren fließen gewichtet ein.
     */
    private int calculateRiskScore(DeviceContext device, 
                                    NetworkContext network,
                                    TemporalContext temporal) {
        int score = 0;

        // Device-Faktoren
        if (!device.isManaged())          score += 25;  // Unmanaged Device
        if (device.deviceId() == null)    score += 15;  // Unbekanntes Gerät

        // Network-Faktoren
        if (!network.isTrustedNetwork())  score += 20;  // Externes Netzwerk
        if (network.isVpn())              score += 5;   // VPN = leicht erhöht
        if (network.geoCountry() != null && BLOCKED_COUNTRIES.contains(network.geoCountry())) score += 40;

        // Temporal-Faktoren
        if (!temporal.isBusinessHours())  score += 10;  // Außerhalb Geschäftszeiten
        if (temporal.isWeekend())         score += 5;   // Wochenende

        return Math.min(score, 100);
    }

    // ── POLICY EVALUATION ────────────────────────────────────────
    private PolicyDecision evaluatePolicy(int riskScore,
                                           DeviceContext device,
                                           NetworkContext network,
                                           TemporalContext temporal) {
        // Hartes Deny: Blockierte Regionen
        if (network.geoCountry() != null && BLOCKED_COUNTRIES.contains(network.geoCountry())) {
            return PolicyDecision.DENY;
        }

        // Hohes Risiko: MFA erforderlich
        if (riskScore >= RISK_THRESHOLD) {
            return PolicyDecision.MFA_REQUIRED;
        }

        // Mittleres Risiko: Zugriff mit eingeschränkten Rechten
        if (riskScore >= 40) {
            return PolicyDecision.ALLOW_RESTRICTED;
        }

        return PolicyDecision.ALLOW;
    }

    private boolean isInSubnet(String ip, String cidr) {
        // Vereinfachte Subnet-Prüfung (in Produktion: Apache Commons Net)
        return ip.startsWith(cidr.split("\\.")[0]);
    }

    // ── Value Objects ────────────────────────────────────────────
    record DeviceContext(String deviceId, String userAgent, 
                         String osVersion, boolean isManaged) {}
    record NetworkContext(String clientIp, String geoCountry, 
                          boolean isTrustedNetwork, boolean isVpn) {}
    record TemporalContext(boolean isBusinessHours, boolean isWeekend) {}

    enum PolicyDecision {
        ALLOW,              // Voller Zugriff
        ALLOW_RESTRICTED,   // Eingeschränkter Zugriff
        MFA_REQUIRED,       // Step-up Authentication nötig
        DENY                // Zugriff verweigert
    }
}
