package com.banglestore.banglestorebackend.controller;

import com.banglestore.banglestorebackend.dto.request.CreateOrderRequest;
import com.banglestore.banglestorebackend.dto.response.ApiResponse;
import com.banglestore.banglestorebackend.dto.response.OrderResponse;
import com.banglestore.banglestorebackend.security.AuthenticatedPrincipal;
import com.banglestore.banglestorebackend.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/orders")
@Validated
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<OrderResponse>> createOrder(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody CreateOrderRequest request
    ) {
        OrderResponse order = orderService.createOrderFromCart(principal.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Order created and awaiting payment.", order));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<OrderResponse>>> listMyOrders(
            @AuthenticationPrincipal AuthenticatedPrincipal principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Orders retrieved.", orderService.listCustomerOrders(principal.id())));
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<ApiResponse<OrderResponse>> getMyOrder(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable @Pattern(regexp = "^ORD-[A-Za-z0-9-]{4,46}$") String orderId
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Order retrieved.", orderService.getCustomerOrder(principal.id(), orderId)));
    }

    @PostMapping("/{orderId}/cancel")
    public ResponseEntity<ApiResponse<OrderResponse>> cancelMyOrder(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable @Pattern(regexp = "^ORD-[A-Za-z0-9-]{4,46}$") String orderId
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Order cancelled.", orderService.cancelCustomerOrder(principal.id(), orderId)));
    }
}
