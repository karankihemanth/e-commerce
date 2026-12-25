package com.banglestore.banglestorebackend.controller;

import com.banglestore.banglestorebackend.dto.request.InitiatePaymentRequest;
import com.banglestore.banglestorebackend.dto.response.ApiResponse;
import com.banglestore.banglestorebackend.dto.response.PaymentResponse;
import com.banglestore.banglestorebackend.security.AuthenticatedPrincipal;
import com.banglestore.banglestorebackend.service.PaymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/payments")
@Validated
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/initiate")
    public ResponseEntity<ApiResponse<PaymentResponse>> initiatePayment(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @RequestHeader(value = "Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody InitiatePaymentRequest request
    ) {
        PaymentResponse payment = paymentService.initiatePayment(principal.id(), request, idempotencyKey);
        return ResponseEntity.ok(ApiResponse.ok("Payment initiated.", payment));
    }

    @PostMapping("/{paymentId}/verify")
    public ResponseEntity<ApiResponse<PaymentResponse>> verifyPayment(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable @Pattern(regexp = "^PAY-[A-Za-z0-9-]{4,46}$") String paymentId
    ) {
        PaymentResponse payment = paymentService.verifyPayment(principal.id(), paymentId);
        return ResponseEntity.ok(ApiResponse.ok("Payment status verified.", payment));
    }

    @PostMapping("/webhook")
    public ResponseEntity<ApiResponse<Void>> webhook(
            @RequestBody String rawBody,
            @RequestHeader(value = "x-webhook-signature", required = false) String signature,
            @RequestHeader(value = "x-webhook-timestamp", required = false) String timestamp
    ) {
        paymentService.processWebhook(rawBody, signature, timestamp);
        return ResponseEntity.ok(ApiResponse.ok("Webhook processed.", null));
    }
}
