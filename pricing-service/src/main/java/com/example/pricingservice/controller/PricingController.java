package com.example.pricingservice.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Random;

@RestController
@RequestMapping("/api/pricing")
public class PricingController {
    
    private final Random random = new Random();

    @GetMapping("/{bookId}")
    public Double getPrice(@PathVariable Long bookId) {
        // Simulate pricing calculation
        // Return a random price between 10.0 and 50.0
        return 10.0 + (random.nextDouble() * 40.0);
    }
}

