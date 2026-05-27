package com.ecommerce.order.service;

import com.ecommerce.order.client.CartClient;
import com.ecommerce.order.client.PaymentClient;
import com.ecommerce.order.client.ProductClient;
import com.ecommerce.order.dto.*;
import com.ecommerce.order.entity.Order;
import com.ecommerce.order.entity.OrderItem;
import com.ecommerce.order.entity.OrderStatus;
import com.ecommerce.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final OrderRepository orderRepository;
    private final ProductClient productClient;
    private final CartClient cartClient;
    private final PaymentClient paymentClient;

    @Transactional
    public OrderResponse createOrder(Long userId, OrderRequest request) {
        log.info("Processing checkout for user: {}", userId);

        // 1. Fetch Cart from Cart Service
        CartDto cart = cartClient.getCart(String.valueOf(userId));
        if (cart == null || cart.getItems() == null || cart.getItems().isEmpty()) {
            throw new IllegalArgumentException("Cannot place order. Shopping cart is empty.");
        }

        // 2. Initialize Order
        Order order = Order.builder()
                .userId(userId)
                .orderStatus(OrderStatus.PENDING)
                .totalAmount(BigDecimal.ZERO)
                .createdAt(LocalDateTime.now())
                .items(new ArrayList<>())
                .build();

        BigDecimal totalAmount = BigDecimal.ZERO;
        List<OrderItem> deductedItems = new ArrayList<>();

        try {
            // 3. Process Cart Items: Verify pricing, deduct stock in Product Service
            for (CartItemDto cartItem : cart.getItems()) {
                ProductResponse product = productClient.getProductById(cartItem.getProductId());
                if (product == null) {
                    throw new IllegalArgumentException("Product not found: " + cartItem.getProductId());
                }

                // Deduct stock (Throws IllegalStateException/Conflict if out of stock)
                productClient.deductStock(cartItem.getProductId(), cartItem.getQuantity());

                OrderItem orderItem = OrderItem.builder()
                        .productId(cartItem.getProductId())
                        .quantity(cartItem.getQuantity())
                        .price(product.getPrice())
                        .build();

                order.addOrderItem(orderItem);
                deductedItems.add(orderItem);

                BigDecimal itemTotal = product.getPrice().multiply(BigDecimal.valueOf(cartItem.getQuantity()));
                totalAmount = totalAmount.add(itemTotal);
            }

            order.setTotalAmount(totalAmount);
            // Save initial order details as PENDING
            order = orderRepository.save(order);

            // 4. Invoke Payment Service for simulated charging
            PaymentRequest paymentRequest = PaymentRequest.builder()
                    .orderId(order.getId())
                    .amount(totalAmount)
                    .paymentMethod(request.getPaymentMethod())
                    .build();

            PaymentResponse paymentResponse = paymentClient.charge(paymentRequest);

            if ("SUCCESS".equalsIgnoreCase(paymentResponse.getStatus())) {
                log.info("Payment successful for order: {}, transaction: {}", order.getId(), paymentResponse.getTransactionId());
                order.setOrderStatus(OrderStatus.CONFIRMED);
                
                // Clear cart asynchronously or synchronously
                cartClient.clearCart(String.valueOf(userId));
            } else {
                log.warn("Payment failed for order: {}, rollback stock...", order.getId());
                order.setOrderStatus(OrderStatus.FAILED);
                compensateStock(deductedItems);
            }

        } catch (Exception e) {
            log.error("Order processing failed for user {}: {}. Compensating stock...", userId, e.getMessage());
            order.setOrderStatus(OrderStatus.FAILED);
            compensateStock(deductedItems);
            throw new IllegalStateException("Order placement failed: " + e.getMessage(), e);
        }

        Order finalSavedOrder = orderRepository.save(order);
        return mapToResponse(finalSavedOrder);
    }

    private void compensateStock(List<OrderItem> items) {
        for (OrderItem item : items) {
            try {
                // Sending negative quantity adds the stock back (Compensating action)
                productClient.deductStock(item.getProductId(), -item.getQuantity());
            } catch (Exception ex) {
                log.error("Failed to compensate stock for product: {}, qty: {}. Error: {}", 
                        item.getProductId(), item.getQuantity(), ex.getMessage());
            }
        }
    }

    public OrderResponse getOrderById(Long id, Long userId) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Order not found with id: " + id));

        if (!order.getUserId().equals(userId)) {
            throw new IllegalArgumentException("Access Denied: You do not own this order.");
        }

        return mapToResponse(order);
    }

    public Page<OrderResponse> getOrdersForUser(Long userId, Pageable pageable) {
        Page<Order> orders = orderRepository.findByUserId(userId, pageable);
        return orders.map(this::mapToResponse);
    }

    private OrderResponse mapToResponse(Order order) {
        List<OrderItemResponse> itemResponses = order.getItems().stream()
                .map(item -> OrderItemResponse.builder()
                        .id(item.getId())
                        .productId(item.getProductId())
                        .quantity(item.getQuantity())
                        .price(item.getPrice())
                        .build())
                .collect(Collectors.toList());

        return OrderResponse.builder()
                .id(order.getId())
                .userId(order.getUserId())
                .orderStatus(order.getOrderStatus().name())
                .totalAmount(order.getTotalAmount())
                .createdAt(order.getCreatedAt())
                .items(itemResponses)
                .build();
    }
}
