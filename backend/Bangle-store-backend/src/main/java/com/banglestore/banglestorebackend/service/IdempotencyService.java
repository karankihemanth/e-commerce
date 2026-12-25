package com.banglestore.banglestorebackend.service;

import com.banglestore.banglestorebackend.entity.Customer;
import com.banglestore.banglestorebackend.entity.IdempotencyKey;
import com.banglestore.banglestorebackend.entity.Order;
import com.banglestore.banglestorebackend.exception.ApiException;
import com.banglestore.banglestorebackend.repository.IdempotencyKeyRepository;
import com.banglestore.banglestorebackend.util.ActorContextHelper;
import com.banglestore.banglestorebackend.util.IdGenerator;
import com.banglestore.banglestorebackend.util.InputValidator;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.util.Optional;

@Service
public class IdempotencyService {

    private final IdempotencyKeyRepository repository;
    private final ActorContextHelper actorContextHelper;
    private final ObjectMapper objectMapper;

    public IdempotencyService(
            IdempotencyKeyRepository repository,
            ActorContextHelper actorContextHelper,
            ObjectMapper objectMapper
    ) {
        this.repository = repository;
        this.actorContextHelper = actorContextHelper;
        this.objectMapper = objectMapper;
    }

    public record BeginResult(IdempotencyKey record, String cachedResponseJson) {
    }

    @Transactional
    public BeginResult begin(Customer customer, String scope, String rawKey, String canonicalPayload) {
        if (!InputValidator.isValidIdempotencyKey(rawKey)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A valid Idempotency-Key header (8-128 alphanumeric chars) is required.");
        }

        String keyHash = CartService.sha256Hex(rawKey.trim());
        String requestHash = CartService.sha256Hex(canonicalPayload);

        Optional<IdempotencyKey> existingOpt = repository
                .findByCustomerIdAndOperationScopeAndIdempotencyKeyHash(customer.getId(), scope, keyHash);

        if (existingOpt.isPresent()) {
            IdempotencyKey existing = existingOpt.get();
            if (!existing.getRequestHash().equals(requestHash)) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "This Idempotency-Key was already used with a different request payload."
                );
            }
            if ("COMPLETED".equals(existing.getStatus()) && existing.getResponseSnapshot() != null) {
                return new BeginResult(existing, existing.getResponseSnapshot());
            }
            if ("PROCESSING".equals(existing.getStatus()) && existing.getExpiresAt().isAfter(OffsetDateTime.now())) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "A matching request is already being processed. Please wait and retry."
                );
            }
        }

        actorContextHelper.setActor("CUSTOMER", customer.getId());
        IdempotencyKey entry = existingOpt.orElseGet(() -> {
            IdempotencyKey created = new IdempotencyKey();
            created.setId(IdGenerator.nextId("IDE"));
            created.setCustomer(customer);
            created.setOperationScope(scope);
            created.setIdempotencyKeyHash(keyHash);
            return created;
        });

        entry.setRequestHash(requestHash);
        entry.setStatus("PROCESSING");
        entry.setExpiresAt(OffsetDateTime.now().plusHours(24));

        try {
            entry = repository.saveAndFlush(entry);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "Duplicate concurrent request detected.");
        }

        return new BeginResult(entry, null);
    }

    @Transactional
    public void complete(IdempotencyKey record, Order order, Object responseBody) {
        actorContextHelper.setActor("SYSTEM", null);
        record.setOrder(order);
        record.setStatus("COMPLETED");
        try {
            record.setResponseSnapshot(objectMapper.writeValueAsString(responseBody));
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to snapshot idempotency result.");
        }
        repository.save(record);
    }

    @Transactional
    public void fail(IdempotencyKey record) {
        actorContextHelper.setActor("SYSTEM", null);
        record.setStatus("FAILED");
        repository.save(record);
    }

    public <T> T deserializeSnapshot(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to read cached idempotent response.");
        }
    }
}
