package de.hska.zerotrust.mesh.order;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import java.time.Instant;
import java.util.*;

@SpringBootApplication
@RestController
@RequestMapping("/api/orders")
public class OrderServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrderServiceApplication.class, args);
    }

    private final RestTemplate restTemplate = new RestTemplate();

    private static final List<Map<String, Object>> ORDERS = List.of(
        Map.of("id", 1, "userId", "admin", "product", "Laptop", "quantity", 1),
        Map.of("id", 2, "userId", "admin", "product", "Monitor", "quantity", 2),
        Map.of("id", 3, "userId", "user1", "product", "Tastatur", "quantity", 1)
    );

    // Keine @PreAuthorize, kein JWT-Filter — Autorisierung durch Istio AuthorizationPolicy
    @GetMapping
    public Map<String, Object> getOrders(
            @RequestHeader(value = "x-forwarded-client-cert", required = false) String clientCert,
            @RequestHeader(value = "x-request-id", required = false) String requestId) {
        return Map.of(
            "orders", ORDERS,
            "mtlsIdentity", clientCert != null ? clientCert : "none",
            "traceId", requestId != null ? requestId : "none",
            "timestamp", Instant.now().toString()
        );
    }

    @GetMapping("/{id}/with-inventory")
    public Map<String, Object> getOrderWithInventory(@PathVariable int id) {
        var order = ORDERS.stream().filter(o -> (int) o.get("id") == id).findFirst();
        if (order.isEmpty()) return Map.of("error", "Not found");
        Map<String, Object> result = new HashMap<>(order.get());
        try {
            // Service-zu-Service: mTLS wird transparent durch Envoy Sidecars erzwungen
            String inv = restTemplate.getForObject(
                "http://inventory-service:8083/api/inventory/" + order.get().get("product"), String.class);
            result.put("inventory", inv);
        } catch (Exception e) {
            result.put("inventory", "unavailable: " + e.getMessage());
        }
        return result;
    }
}
