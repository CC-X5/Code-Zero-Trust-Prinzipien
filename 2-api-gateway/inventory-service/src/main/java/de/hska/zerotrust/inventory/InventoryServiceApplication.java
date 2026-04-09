package de.hska.zerotrust.inventory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.*;

@SpringBootApplication @RestController @RequestMapping("/api/inventory")
public class InventoryServiceApplication {
    public static void main(String[] args) { SpringApplication.run(InventoryServiceApplication.class, args); }
    private static final Map<String, Map<String, Object>> INV = Map.of(
        "Laptop", Map.of("product", "Laptop", "stock", 15, "price", 999.99),
        "Monitor", Map.of("product", "Monitor", "stock", 42, "price", 349.99),
        "Tastatur", Map.of("product", "Tastatur", "stock", 128, "price", 79.99));
    @GetMapping
    public Map<String, Object> getAll(@RequestHeader(value = "X-User-Id", required = false) String userId) {
        return Map.of("inventory", INV.values(), "requestedBy", userId != null ? userId : "unknown", "timestamp", Instant.now().toString());
    }
    @GetMapping("/{product}")
    public Map<String, Object> get(@PathVariable String product) {
        return INV.getOrDefault(product, Map.of("error", "Not found"));
    }
}
