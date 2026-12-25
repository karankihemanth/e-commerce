package com.banglestore.banglestorebackend.controller;

import com.banglestore.banglestorebackend.dto.request.*;
import com.banglestore.banglestorebackend.dto.response.AdminOtpChallengeResponse;
import com.banglestore.banglestorebackend.dto.response.ApiResponse;
import com.banglestore.banglestorebackend.dto.response.AuthTokenResponse;
import com.banglestore.banglestorebackend.dto.response.CustomerResponse;
import com.banglestore.banglestorebackend.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@Validated
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register/request-otp")
    public ResponseEntity<ApiResponse<Void>> requestRegistrationOtp(@Valid @RequestBody RegisterRequest request) {
        String message = authService.requestCustomerRegistrationOtp(request);
        return ResponseEntity.ok(ApiResponse.ok(message, null));
    }

    @PostMapping("/register/verify-otp")
    public ResponseEntity<ApiResponse<CustomerResponse>> verifyRegistrationOtp(@Valid @RequestBody VerifyOtpRequest request) {
        CustomerResponse created = authService.verifyCustomerRegistrationOtp(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Registration successful. You may now sign in.", created));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> login(@Valid @RequestBody LoginRequest request) {
        AuthTokenResponse token = authService.loginCustomer(request);
        return ResponseEntity.ok(ApiResponse.ok("Signed in successfully.", token));
    }

    @PostMapping("/otp/resend")
    public ResponseEntity<ApiResponse<Void>> resendOtp(@Valid @RequestBody ResendOtpRequest request) {
        String message = authService.resendOtp(request);
        return ResponseEntity.ok(ApiResponse.ok(message, null));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        String message = authService.forgotPassword(request);
        return ResponseEntity.ok(ApiResponse.ok(message, null));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.ok("Password updated successfully. Please sign in.", null));
    }

    @PostMapping("/admin/login")
    public ResponseEntity<ApiResponse<AdminOtpChallengeResponse>> adminLogin(@Valid @RequestBody LoginRequest request) {
        AdminOtpChallengeResponse challenge = authService.initiateAdminLogin(request);
        return ResponseEntity.ok(ApiResponse.ok("Verification code sent to administrator email.", challenge));
    }

    @PostMapping("/admin/verify-otp")
    public ResponseEntity<ApiResponse<AuthTokenResponse>> verifyAdminOtp(@Valid @RequestBody VerifyOtpRequest request) {
        AuthTokenResponse token = authService.verifyAdminLoginOtp(request);
        return ResponseEntity.ok(ApiResponse.ok("Administrator authentication successful.", token));
    }
}
