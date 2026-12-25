package com.banglestore.banglestorebackend.controller;

import com.banglestore.banglestorebackend.dto.request.CartItemQuantityRequest;
import com.banglestore.banglestorebackend.dto.request.CartItemRequest;
import com.banglestore.banglestorebackend.dto.response.ApiResponse;
import com.banglestore.banglestorebackend.dto.response.CartResponse;
import com.banglestore.banglestorebackend.security.AuthenticatedPrincipal;
import com.banglestore.banglestorebackend.service.CartService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/cart")
@Validated
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<CartResponse>> getCart(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @RequestHeader(value = "X-Cart-Token", required = false) String guestToken
    ) {
        CartResponse cart = cartService.getOrCreateCart(customerId(principal), guestToken);
        return withCartHeader(cart, "Cart retrieved.");
    }

    @PostMapping("/items")
    public ResponseEntity<ApiResponse<CartResponse>> addItem(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @RequestHeader(value = "X-Cart-Token", required = false) String guestToken,
            @Valid @RequestBody CartItemRequest request
    ) {
        CartResponse cart = cartService.addItem(customerId(principal), guestToken, request);
        return withCartHeader(cart, "Item added to cart.");
    }

    @PutMapping("/items/{itemId}")
    public ResponseEntity<ApiResponse<CartResponse>> updateQuantity(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @RequestHeader(value = "X-Cart-Token", required = false) String guestToken,
            @PathVariable @Pattern(regexp = "^CIT-[A-Za-z0-9-]{4,46}$") String itemId,
            @Valid @RequestBody CartItemQuantityRequest request
    ) {
        CartResponse cart = cartService.updateQuantity(customerId(principal), guestToken, itemId, request);
        return withCartHeader(cart, "Cart quantity updated.");
    }

    @DeleteMapping("/items/{itemId}")
    public ResponseEntity<ApiResponse<CartResponse>> removeItem(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @RequestHeader(value = "X-Cart-Token", required = false) String guestToken,
            @PathVariable @Pattern(regexp = "^CIT-[A-Za-z0-9-]{4,46}$") String itemId
    ) {
        CartResponse cart = cartService.removeItem(customerId(principal), guestToken, itemId);
        return withCartHeader(cart, "Item removed from cart.");
    }

    @PostMapping("/merge")
    public ResponseEntity<ApiResponse<CartResponse>> mergeCart(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @RequestHeader(value = "X-Cart-Token", required = false) String guestToken
    ) {
        CartResponse cart = cartService.mergeGuestCart(principal.id(), guestToken);
        return ResponseEntity.ok(ApiResponse.ok("Guest cart merged.", cart));
    }

    private String customerId(AuthenticatedPrincipal principal) {
        return (principal != null && principal.isCustomer()) ? principal.id() : null;
    }

    private ResponseEntity<ApiResponse<CartResponse>> withCartHeader(CartResponse cart, String message) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
        if (cart.guestToken() != null) {
            builder.header("X-Cart-Token", cart.guestToken());
        }
        return builder.body(ApiResponse.ok(message, cart));
    }
}
