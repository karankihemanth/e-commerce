package com.banglestore.banglestorebackend.controller;

import com.banglestore.banglestorebackend.dto.response.ApiResponse;
import com.banglestore.banglestorebackend.dto.response.ProductResponse;
import com.banglestore.banglestorebackend.service.FileStorageService;
import com.banglestore.banglestorebackend.service.ProductService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

@RestController
@RequestMapping("/api/v1/products")
@Validated
public class ProductController {

    private final ProductService productService;
    private final FileStorageService fileStorageService;

    public ProductController(ProductService productService, FileStorageService fileStorageService) {
        this.productService = productService;
        this.fileStorageService = fileStorageService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<ProductResponse>>> listProducts(
            @RequestParam(required = false) @Pattern(regexp = "^(|REGULAR|PREMIUM|THREAD_ART)$") String category,
            @RequestParam(required = false) @Size(max = 100) String q,
            @RequestParam(defaultValue = "false") boolean availableOnly,
            @RequestParam(defaultValue = "newest") @Pattern(regexp = "^(newest|price_asc|price_desc|name_asc)$") String sort,
            @RequestParam(defaultValue = "0") @Min(0) @Max(500) int page,
            @RequestParam(defaultValue = "12") @Min(1) @Max(48) int size
    ) {
        Page<ProductResponse> result = productService.listStorefrontProducts(category, q, availableOnly, sort, page, size);
        return ResponseEntity.ok(ApiResponse.ok("Products retrieved.", result));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ProductResponse>> getProduct(
            @PathVariable @Pattern(regexp = "^PRD-[A-Za-z0-9-]{4,46}$") String id
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Product retrieved.", productService.getActiveProduct(id)));
    }

    @GetMapping("/images/{filename}")
    public ResponseEntity<Resource> serveImage(
            @PathVariable @Pattern(regexp = "^[a-z0-9_]{1,80}_[0-9]{17}\\.(jpg|jpeg|png)$") String filename
    ) {
        Resource resource = fileStorageService.loadImage(filename);
        MediaType mediaType = fileStorageService.resolveMediaType(filename);
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .header("Cross-Origin-Resource-Policy", "cross-origin")
                .body(resource);
    }
}
