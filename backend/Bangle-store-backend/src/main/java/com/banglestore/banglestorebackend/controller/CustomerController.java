package com.banglestore.banglestorebackend.controller;

import com.banglestore.banglestorebackend.dto.request.UpdateCustomerProfileRequest;
import com.banglestore.banglestorebackend.dto.response.ApiResponse;
import com.banglestore.banglestorebackend.dto.response.CustomerResponse;
import com.banglestore.banglestorebackend.security.AuthenticatedPrincipal;
import com.banglestore.banglestorebackend.service.CustomerService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/customer")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<CustomerResponse>> getProfile(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.ok("Profile retrieved.", customerService.getProfile(principal.id())));
    }

    @PutMapping("/me")
    public ResponseEntity<ApiResponse<CustomerResponse>> updateProfile(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody UpdateCustomerProfileRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Profile updated.", customerService.updateProfile(principal.id(), request)));
    }
}
