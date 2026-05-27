package com.ecommerce.order.client;

import com.ecommerce.order.dto.ProductResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

@FeignClient(name = "product-catalog-service", path = "/api/v1/products")
public interface ProductClient {

    @GetMapping("/{id}")
    ProductResponse getProductById(@PathVariable("id") Long id);

    @PostMapping("/{id}/deduct-stock")
    void deductStock(@PathVariable("id") Long id, @RequestParam("quantity") int quantity);
}
