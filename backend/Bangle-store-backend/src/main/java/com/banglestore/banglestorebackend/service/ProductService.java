package com.banglestore.banglestorebackend.service;

import com.banglestore.banglestorebackend.dto.request.ProductRequest;
import com.banglestore.banglestorebackend.dto.response.ProductResponse;
import com.banglestore.banglestorebackend.entity.Product;
import com.banglestore.banglestorebackend.exception.ApiException;
import com.banglestore.banglestorebackend.repository.ProductRepository;
import com.banglestore.banglestorebackend.util.ActorContextHelper;
import com.banglestore.banglestorebackend.util.IdGenerator;
import com.banglestore.banglestorebackend.util.InputSanitizer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final FileStorageService fileStorageService;
    private final ActorContextHelper actorContextHelper;

    public ProductService(
            ProductRepository productRepository,
            FileStorageService fileStorageService,
            ActorContextHelper actorContextHelper
    ) {
        this.productRepository = productRepository;
        this.fileStorageService = fileStorageService;
        this.actorContextHelper = actorContextHelper;
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> listStorefrontProducts(
            String category,
            String query,
            boolean availableOnly,
            String sortBy,
            int page,
            int size
    ) {
        String cleanCategory = normalizeCategoryFilter(category);
        String cleanQuery = escapeLike(InputSanitizer.sanitizeSingleLine(query));
        boolean hasCategory = cleanCategory != null;
        boolean hasQuery = cleanQuery != null;
        String pattern = hasQuery ? "%" + cleanQuery.toLowerCase(Locale.ROOT) + "%" : "";
        Pageable pageable = PageRequest.of(page, size, resolveSort(sortBy));
        return productRepository.searchStorefront(
                        hasCategory, hasCategory ? cleanCategory : "",
                        hasQuery, pattern,
                        availableOnly, pageable)
                .map(ProductService::toResponse);
    }

    @Transactional(readOnly = true)
    public ProductResponse getActiveProduct(String productId) {
        Product product = productRepository.findByIdAndStatus(productId, "ACTIVE")
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bangle design not found."));
        return toResponse(product);
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> listAdminProducts(String status, String category, String query, int page, int size) {
        String cleanStatus = (status == null || status.isBlank()) ? null : status.trim().toUpperCase();
        String cleanCategory = normalizeCategoryFilter(category);
        String cleanQuery = escapeLike(InputSanitizer.sanitizeSingleLine(query));
        boolean hasStatus = cleanStatus != null;
        boolean hasCategory = cleanCategory != null;
        boolean hasQuery = cleanQuery != null;
        String pattern = hasQuery ? "%" + cleanQuery.toLowerCase(Locale.ROOT) + "%" : "";
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return productRepository.searchAdmin(
                        hasStatus, hasStatus ? cleanStatus : "",
                        hasCategory, hasCategory ? cleanCategory : "",
                        hasQuery, pattern,
                        pageable)
                .map(ProductService::toResponse);
    }

    @Transactional
    public ProductResponse createProductWithImages(ProductRequest request, List<MultipartFile> files, String adminId) {
        if (files == null || files.isEmpty() || files.stream().allMatch(f -> f == null || f.isEmpty())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please upload at least one product photo (JPG, JPEG, or PNG).");
        }
        List<String> storedNames = fileStorageService.storeImages(files);

        try {
            actorContextHelper.setActor("ADMIN", adminId);

            Product product = new Product();
            product.setId(IdGenerator.nextId("PRD"));
            product.setName(InputSanitizer.sanitizeSingleLine(request.name()));
            product.setDescription(InputSanitizer.sanitizeMultiline(request.description()));
            product.setCategory(request.category().trim().toUpperCase());
            product.setPrice(request.price());
            product.setStockQuantity(request.stockQuantity());
            product.setStatus(request.status() == null || request.status().isBlank() ? "ACTIVE" : request.status());
            product.setImages(new ArrayList<>(storedNames));

            product = productRepository.save(product);
            return toResponse(product);
        } catch (RuntimeException ex) {
            for (String filename : storedNames) {
                fileStorageService.deleteQuietly(filename);
            }
            throw ex;
        }
    }

    @Transactional
    public ProductResponse updateProduct(String productId, ProductRequest request, String adminId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Product not found."));

        actorContextHelper.setActor("ADMIN", adminId);
        product.setName(InputSanitizer.sanitizeSingleLine(request.name()));
        product.setDescription(InputSanitizer.sanitizeMultiline(request.description()));
        product.setCategory(request.category().trim().toUpperCase());
        product.setPrice(request.price());
        product.setStockQuantity(request.stockQuantity());
        if (request.status() != null && !request.status().isBlank()) {
            product.setStatus(request.status());
        }

        product = productRepository.save(product);
        return toResponse(product);
    }

    @Transactional
    public ProductResponse updateProductStatus(String productId, String status, String adminId) {
        if (!"ACTIVE".equals(status) && !"DRAFT".equals(status) && !"DELETED".equals(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Status must be ACTIVE, DRAFT, or DELETED.");
        }
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Product not found."));

        actorContextHelper.setActor("ADMIN", adminId);
        product.setStatus(status);
        product = productRepository.save(product);
        return toResponse(product);
    }

    @Transactional
    public ProductResponse addImages(String productId, List<MultipartFile> files, String adminId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Product not found."));

        List<String> storedNames = fileStorageService.storeImages(files);

        actorContextHelper.setActor("ADMIN", adminId);
        List<String> merged = new ArrayList<>(product.getImages() == null ? List.of() : product.getImages());
        merged.addAll(storedNames);
        product.setImages(merged);
        product = productRepository.save(product);

        return toResponse(product);
    }

    @Transactional
    public ProductResponse removeImage(String productId, String filename, String adminId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Product not found."));

        List<String> current = new ArrayList<>(product.getImages() == null ? List.of() : product.getImages());
        if (!current.contains(filename)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Image not attached to this product.");
        }
        if ("ACTIVE".equals(product.getStatus()) && current.size() <= 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A live product must keep at least one photo. Add another photo before removing this one.");
        }
        current.remove(filename);

        actorContextHelper.setActor("ADMIN", adminId);
        product.setImages(current);
        product = productRepository.save(product);
        fileStorageService.deleteQuietly(filename);

        return toResponse(product);
    }

    private String escapeLike(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private String normalizeCategoryFilter(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        String normalized = category.trim().toUpperCase();
        if (!"REGULAR".equals(normalized) && !"PREMIUM".equals(normalized) && !"THREAD_ART".equals(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unsupported category filter.");
        }
        return normalized;
    }

    private Sort resolveSort(String sortBy) {
        if ("price_asc".equalsIgnoreCase(sortBy)) {
            return Sort.by(Sort.Direction.ASC, "price");
        }
        if ("price_desc".equalsIgnoreCase(sortBy)) {
            return Sort.by(Sort.Direction.DESC, "price");
        }
        if ("name_asc".equalsIgnoreCase(sortBy)) {
            return Sort.by(Sort.Direction.ASC, "name");
        }
        return Sort.by(Sort.Direction.DESC, "createdAt");
    }

    public static ProductResponse toResponse(Product p) {
        List<String> images = p.getImages() == null ? List.of() : p.getImages();
        List<String> imageUrls = images.stream()
                .map(name -> "/api/v1/products/images/" + name)
                .toList();
        return new ProductResponse(
                p.getId(),
                p.getName(),
                p.getDescription(),
                p.getCategory(),
                p.getPrice(),
                p.getStockQuantity(),
                "ACTIVE".equals(p.getStatus()) && p.getStockQuantity() > 0,
                images,
                imageUrls,
                p.getVersion(),
                p.getStatus(),
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}
