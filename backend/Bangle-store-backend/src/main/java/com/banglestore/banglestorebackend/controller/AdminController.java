package com.banglestore.banglestorebackend.controller;

import com.banglestore.banglestorebackend.dto.request.ProductRequest;
import com.banglestore.banglestorebackend.dto.request.UpdateOrderStatusRequest;
import com.banglestore.banglestorebackend.dto.response.*;
import com.banglestore.banglestorebackend.security.AuthenticatedPrincipal;
import com.banglestore.banglestorebackend.service.AdminService;
import com.banglestore.banglestorebackend.service.PaymentService;
import com.banglestore.banglestorebackend.service.ProductService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
@Validated
public class AdminController {

    private final AdminService adminService;
    private final ProductService productService;
    private final PaymentService paymentService;

    public AdminController(
            AdminService adminService,
            ProductService productService,
            PaymentService paymentService
    ) {
        this.adminService = adminService;
        this.productService = productService;
        this.paymentService = paymentService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<ApiResponse<AdminDashboardResponse>> dashboard() {
        return ResponseEntity.ok(ApiResponse.ok("Dashboard retrieved.", adminService.getDashboard()));
    }

    @GetMapping("/products")
    public ResponseEntity<ApiResponse<Page<ProductResponse>>> listProducts(
            @RequestParam(required = false) @Pattern(regexp = "^(|ACTIVE|DRAFT|DELETED)$") String status,
            @RequestParam(required = false) @Pattern(regexp = "^(|REGULAR|PREMIUM|THREAD_ART)$") String category,
            @RequestParam(required = false) @Size(max = 100) String q,
            @RequestParam(defaultValue = "0") @Min(0) @Max(500) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Products retrieved.", productService.listAdminProducts(status, category, q, page, size)));
    }

    @PostMapping(value = "/products", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ProductResponse>> createProduct(
            @AuthenticationPrincipal AuthenticatedPrincipal admin,
            @RequestPart("product") @Valid ProductRequest request,
            @RequestPart("images") List<MultipartFile> images
    ) {
        ProductResponse created = productService.createProductWithImages(request, images, admin.id());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Product added.", created));
    }

    @PutMapping("/products/{id}")
    public ResponseEntity<ApiResponse<ProductResponse>> updateProduct(
            @AuthenticationPrincipal AuthenticatedPrincipal admin,
            @PathVariable @Pattern(regexp = "^PRD-[A-Za-z0-9-]{4,46}$") String id,
            @Valid @RequestBody ProductRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Product updated.", productService.updateProduct(id, request, admin.id())));
    }

    @PatchMapping("/products/{id}/status")
    public ResponseEntity<ApiResponse<ProductResponse>> updateProductStatus(
            @AuthenticationPrincipal AuthenticatedPrincipal admin,
            @PathVariable @Pattern(regexp = "^PRD-[A-Za-z0-9-]{4,46}$") String id,
            @RequestParam @Pattern(regexp = "^(ACTIVE|DRAFT|DELETED)$") String status
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Product status updated.", productService.updateProductStatus(id, status, admin.id())));
    }

    @PostMapping(value = "/products/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ProductResponse>> uploadProductImages(
            @AuthenticationPrincipal AuthenticatedPrincipal admin,
            @PathVariable @Pattern(regexp = "^PRD-[A-Za-z0-9-]{4,46}$") String id,
            @RequestPart("images") List<MultipartFile> images
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Images uploaded and verified.", productService.addImages(id, images, admin.id())));
    }

    @DeleteMapping("/products/{id}/images/{filename}")
    public ResponseEntity<ApiResponse<ProductResponse>> deleteProductImage(
            @AuthenticationPrincipal AuthenticatedPrincipal admin,
            @PathVariable @Pattern(regexp = "^PRD-[A-Za-z0-9-]{4,46}$") String id,
            @PathVariable @Pattern(regexp = "^[a-z0-9_]{1,80}_[0-9]{17}\\.(jpg|jpeg|png)$") String filename
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Image removed.", productService.removeImage(id, filename, admin.id())));
    }

    @GetMapping("/customers")
    public ResponseEntity<ApiResponse<Page<CustomerResponse>>> listCustomers(
            @RequestParam(defaultValue = "0") @Min(0) @Max(500) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Customers retrieved.", adminService.listCustomers(page, size)));
    }

    @GetMapping("/orders")
    public ResponseEntity<ApiResponse<Page<OrderResponse>>> listOrders(
            @RequestParam(required = false) @Pattern(regexp = "^(|PENDING_PAYMENT|PAID|PROCESSING|PACKED|SHIPPED|DELIVERED|CANCELLED|PAYMENT_FAILED|REFUND_PENDING|REFUNDED|EXPIRED)$") String status,
            @RequestParam(defaultValue = "0") @Min(0) @Max(500) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Orders retrieved.", adminService.listOrders(status, page, size)));
    }

    @PatchMapping("/orders/{id}/status")
    public ResponseEntity<ApiResponse<OrderResponse>> updateOrderStatus(
            @AuthenticationPrincipal AuthenticatedPrincipal admin,
            @PathVariable @Pattern(regexp = "^ORD-[A-Za-z0-9-]{4,46}$") String id,
            @Valid @RequestBody UpdateOrderStatusRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Order status updated.", adminService.updateOrderStatus(id, request.status(), admin.id())));
    }

    @GetMapping("/payments")
    public ResponseEntity<ApiResponse<Page<PaymentResponse>>> listPayments(
            @RequestParam(defaultValue = "0") @Min(0) @Max(500) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Payments retrieved.", adminService.listPayments(page, size)));
    }

    @PostMapping("/orders/{id}/refund")
    public ResponseEntity<ApiResponse<PaymentResponse>> refundOrder(
            @AuthenticationPrincipal AuthenticatedPrincipal admin,
            @PathVariable @Pattern(regexp = "^ORD-[A-Za-z0-9-]{4,46}$") String id,
            @RequestParam(defaultValue = "Administrative refund") @Size(max = 200) String reason
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Refund processed.", paymentService.refundOrder(id, admin.id(), reason)));
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<ApiResponse<Page<AuditLogResponse>>> listAuditLogs(
            @RequestParam(required = false) @Pattern(regexp = "^(|[a-z_]{2,40})$") String tableName,
            @RequestParam(defaultValue = "0") @Min(0) @Max(500) int page,
            @RequestParam(defaultValue = "30") @Min(1) @Max(100) int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Audit logs retrieved.", adminService.listAuditLogs(tableName, page, size)));
    }
}
