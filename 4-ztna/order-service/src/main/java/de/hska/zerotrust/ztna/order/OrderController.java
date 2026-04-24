package de.hska.zerotrust.ztna.order;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.*;

@CrossOrigin(origins = "*")
@RestController @RequestMapping("/api/orders")
public class OrderController {
    private static final List<Map<String, Object>> ORDERS = List.of(
        Map.of("id", 1, "product", "Laptop"), Map.of("id", 2, "product", "Monitor"));

    @GetMapping
    public Map<String, Object> getOrders(
            @RequestAttribute(value = "X-Risk-Score", required = false) Integer riskScore,
            @RequestAttribute(value = "X-Policy-Decision", required = false) String decision) {
        return Map.of(
            "orders", ORDERS,
            "riskScore", riskScore != null ? riskScore : -1,
            "policyDecision", decision != null ? decision : "unknown",
            "timestamp", Instant.now().toString());
    }
}
