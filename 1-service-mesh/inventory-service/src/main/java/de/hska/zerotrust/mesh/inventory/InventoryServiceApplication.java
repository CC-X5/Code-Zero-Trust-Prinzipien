package de.hska.zerotrust.mesh.inventory;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.*;

@SpringBootApplication
@RestController
@RequestMapping("/api/inventory")
public class InventoryServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(InventoryServiceApplication.class, args);
    }

    private static final Map<String, Map<String, Object>> INVENTORY = Map.of(
        "Laptop", Map.of("product", "Laptop", "stock", 15, "price", 999.99),
        "Monitor", Map.of("product", "Monitor", "stock", 42, "price", 349.99),
        "Tastatur", Map.of("product", "Tastatur", "stock", 128, "price", 79.99)
    );

    @GetMapping
    public Map<String, Object> getAll() {
        return Map.of("inventory", INVENTORY.values(), "timestamp", Instant.now().toString());
    }

    @GetMapping("/{product}")
    public Map<String, Object> getProduct(@PathVariable String product) {
        return INVENTORY.getOrDefault(product, Map.of("error", "Not found"));
    }
}
