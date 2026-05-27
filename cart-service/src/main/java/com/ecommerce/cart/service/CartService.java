package com.ecommerce.cart.service;

import com.ecommerce.cart.dto.CartDto;
import com.ecommerce.cart.dto.CartItemDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CartService {

    private final RedisTemplate<String, Object> redisTemplate;
    
    private static final String CART_KEY_PREFIX = "cart:";

    public CartDto getCart(Long userId) {
        String key = CART_KEY_PREFIX + userId;
        Map<Object, Object> hashEntries = redisTemplate.opsForHash().entries(key);
        
        List<CartItemDto> items = new ArrayList<>();
        hashEntries.forEach((productIdObj, quantityObj) -> {
            Long productId = Long.valueOf(productIdObj.toString());
            Integer quantity = Integer.valueOf(quantityObj.toString());
            items.add(new CartItemDto(productId, quantity));
        });

        return CartDto.builder()
                .userId(userId)
                .items(items)
                .build();
    }

    public void addItemToCart(Long userId, CartItemDto item) {
        String key = CART_KEY_PREFIX + userId;
        String productIdStr = String.valueOf(item.getProductId());
        
        Object existingQty = redisTemplate.opsForHash().get(key, productIdStr);
        int finalQty = item.getQuantity();
        if (existingQty != null) {
            finalQty += Integer.parseInt(existingQty.toString());
        }

        redisTemplate.opsForHash().put(key, productIdStr, String.valueOf(finalQty));
    }

    public void removeItemFromCart(Long userId, Long productId) {
        String key = CART_KEY_PREFIX + userId;
        redisTemplate.opsForHash().delete(key, String.valueOf(productId));
    }

    public void clearCart(Long userId) {
        String key = CART_KEY_PREFIX + userId;
        redisTemplate.delete(key);
    }
}
