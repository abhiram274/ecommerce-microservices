package com.ecommerce.payment.service;

import com.ecommerce.payment.dto.PaymentRequest;
import com.ecommerce.payment.dto.PaymentResponse;
import com.ecommerce.payment.entity.Transaction;
import com.ecommerce.payment.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private final TransactionRepository transactionRepository;

    @Transactional
    public PaymentResponse processPayment(PaymentRequest request) {
        log.info("Processing payment for order: {}, amount: {}", request.getOrderId(), request.getAmount());

        String transactionId = UUID.randomUUID().toString();
        String status = "SUCCESS";
        String message = "Payment processed successfully";

        // Simulating failure cases:
        // 1. If method is MOCK_FAIL
        // 2. If amount is extremely high (> $10,000)
        if ("MOCK_FAIL".equalsIgnoreCase(request.getPaymentMethod()) || 
            request.getAmount().compareTo(BigDecimal.valueOf(10000)) > 0) {
            status = "FAILED";
            message = "Simulated payment failure (insufficient funds or billing decline)";
        }

        Transaction transaction = Transaction.builder()
                .orderId(request.getOrderId())
                .amount(request.getAmount())
                .transactionId(transactionId)
                .status(status)
                .paymentMethod(request.getPaymentMethod())
                .createdAt(LocalDateTime.now())
                .build();

        transactionRepository.save(transaction);

        return PaymentResponse.builder()
                .transactionId(transactionId)
                .orderId(request.getOrderId())
                .status(status)
                .message(message)
                .build();
    }

    public PaymentResponse getTransactionByOrderId(Long orderId) {
        Transaction tx = transactionRepository.findByOrderId(orderId)
                .orElseThrow(() -> new IllegalArgumentException("No transaction found for order ID: " + orderId));

        return PaymentResponse.builder()
                .transactionId(tx.getTransactionId())
                .orderId(tx.getOrderId())
                .status(tx.getStatus())
                .message("Retrieved transaction history successfully")
                .build();
    }
}
