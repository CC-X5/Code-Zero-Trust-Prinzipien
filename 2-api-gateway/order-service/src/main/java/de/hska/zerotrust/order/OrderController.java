package de.hska.zerotrust.order;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import java.time.Instant;
import java.util.*;

@RestController @RequestMapping("/api/orders")
public class OrderController {
    @Value("${inventory-service.url:http://inventory-service:8083}")
    private String inventoryUrl;
    private final RestTemplate rest = new RestTemplate();
    private static final List<Map<String, Object>> ORDERS = List.of(
        Map.of("id", 1, "userId", "admin", "product", "Laptop", "quantity", 1, "status", "DELIVERED"),
        Map.of("id", 2, "userId", "admin", "product", "Monitor", "quantity", 2, "status", "SHIPPED"),
        Map.of("id", 3, "userId", "user1", "product", "Tastatur", "quantity", 1, "status", "PENDING"));

    @GetMapping
    public Map<String, Object> getOrders(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Roles", required = false) String roles) {
        List<Map<String, Object>> filtered = (roles != null && roles.contains("ROLE_ADMIN"))
            ? ORDERS : ORDERS.stream().filter(o -> userId != null && userId.equals(o.get("userId"))).toList();
        return Map.of("orders", filtered, "count", filtered.size(), "requestedBy", userId != null ? userId : "unknown", "timestamp", Instant.now().toString());
    }

    @GetMapping("/{id}")
    public Map<String, Object> getOrder(@PathVariable int id,
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Roles", required = false) String roles) {
        return ORDERS.stream().filter(o -> (int) o.get("id") == id)
            .filter(o -> (roles != null && roles.contains("ROLE_ADMIN")) || o.get("userId").equals(userId))
            .findFirst().map(o -> { Map<String, Object> r = new HashMap<>(o);
                try { r.put("inventory", rest.getForObject(inventoryUrl + "/api/inventory/" + o.get("product"), String.class)); }
                catch (Exception e) { r.put("inventory", "unavailable"); } return r; })
            .map(o -> (Map<String, Object>) o).orElse(Map.of("error", "Not found or access denied"));
    }
}
