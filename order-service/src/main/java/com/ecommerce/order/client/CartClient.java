package com.ecommerce.order.client;

import com.ecommerce.order.dto.CartDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "cart-service", path = "/api/v1/cart")
public interface CartClient {

    @GetMapping
    CartDto getCart(@RequestHeader("X-User-Id") String userId);

    @PostMapping("/clear")
    void clearCart(@RequestHeader("X-User-Id") String userId);
}
