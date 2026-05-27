package com.ecommerce.order.service;

import com.ecommerce.order.client.CartClient;
import com.ecommerce.order.dto.CartItemDto;
import com.ecommerce.order.dto.OrderRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@RequiredArgsConstructor
@Slf4j
public class StressTestService {

    private final OrderService orderService;
    private final CartClient cartClient;

    public Map<String, Object> runStressTest(int totalTransactions, int concurrencyLimit) {
        log.info("Starting stress test with {} transactions using Virtual Threads...", totalTransactions);
        
        long startTime = System.currentTimeMillis();
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);
        AtomicInteger retryCount = new AtomicInteger(0);
        
        Map<String, Integer> failureDetails = new ConcurrentHashMap<>();
        Random random = new Random();

        // 1. Spawning a Java 21 Virtual Thread Executor
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 1; i <= totalTransactions; i++) {
                final long userId = (random.nextInt(50) + 1); // Mock 50 unique users
                final long productId = (random.nextInt(5) + 1);  // Mock buying one of 5 products
                
                executor.submit(() -> {
                    // Prepare Cart for the user
                    try {
                        cartClient.clearCart(String.valueOf(userId));
                        cartClient.addItemToCart(String.valueOf(userId), new CartItemDto(productId, 1));
                    } catch (Exception e) {
                        failureCount.incrementAndGet();
                        failureDetails.merge("Cart-Setup: " + e.getMessage(), 1, Integer::sum);
                        return;
                    }

                    // Execute Checkout with Retry on Optimistic Locking
                    int maxRetries = 3;
                    for (int attempt = 1; attempt <= maxRetries; attempt++) {
                        try {
                            orderService.createOrder(userId, new OrderRequest("MOCK_CARD"));
                            successCount.incrementAndGet();
                            break; // Success, exit retry loop
                        } catch (Exception e) {
                            String msg = e.getMessage();
                            
                            // Check if this is an Optimistic Locking conflict
                            boolean isLockingConflict = msg != null && (msg.contains("Optimistic") || msg.contains("ObjectOptimisticLocking"));
                            
                            if (isLockingConflict && attempt < maxRetries) {
                                retryCount.incrementAndGet();
                                try {
                                    Thread.sleep(random.nextInt(30) + 10); // Backoff retry delay
                                } catch (InterruptedException ie) {
                                    Thread.currentThread().interrupt();
                                }
                            } else {
                                failureCount.incrementAndGet();
                                String errorKey = e.getClass().getSimpleName() + ": " + (msg != null ? msg : "Unknown");
                                failureDetails.merge(errorKey, 1, Integer::sum);
                                break; // Exit retry loop
                            }
                        }
                    }
                });
            }
            
            executor.shutdown();
            executor.awaitTermination(5, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            log.error("Stress test interrupted", e);
            Thread.currentThread().interrupt();
        }

        long endTime = System.currentTimeMillis();
        long durationMs = endTime - startTime;
        double tps = (double) totalTransactions / ((double) durationMs / 1000.0);

        Map<String, Object> results = new ConcurrentHashMap<>();
        results.put("totalTransactionsPlaced", totalTransactions);
        results.put("successfulOrders", successCount.get());
        results.put("failedOrders", failureCount.get());
        results.put("optimisticLockRetriesTriggered", retryCount.get());
        results.put("totalDurationMs", durationMs);
        results.put("transactionsPerSecond", Math.round(tps * 100.0) / 100.0);
        results.put("failureLogsBreakdown", failureDetails);

        log.info("Stress test completed in {} ms. Success: {}, Failures: {}, Retries: {}, TPS: {}", 
                durationMs, successCount.get(), failureCount.get(), retryCount.get(), tps);

        return results;
    }
}
