package com.example.bookservice.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class PricingService {
    
    private final RestTemplate restTemplate;
    private final String pricingServiceUrl;

    public PricingService(@Value("${pricing.service.url}") String pricingServiceUrl) {
        this.restTemplate = new RestTemplate();
        this.pricingServiceUrl = pricingServiceUrl;
    }

    public Double getPrice(Long bookId) {
        try {
            String url = pricingServiceUrl + "/api/pricing/" + bookId;
            Double price = restTemplate.getForObject(url, Double.class);
            return price != null ? price : 0.0;
        } catch (Exception e) {
            // Fallback: return 0.0 if pricing service is unavailable
            return 0.0;
        }
    }
}

