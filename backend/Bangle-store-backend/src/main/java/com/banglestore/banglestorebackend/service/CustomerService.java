package com.banglestore.banglestorebackend.service;

import com.banglestore.banglestorebackend.dto.request.UpdateCustomerProfileRequest;
import com.banglestore.banglestorebackend.dto.response.CustomerResponse;
import com.banglestore.banglestorebackend.entity.Customer;
import com.banglestore.banglestorebackend.exception.ApiException;
import com.banglestore.banglestorebackend.repository.CustomerRepository;
import com.banglestore.banglestorebackend.util.ActorContextHelper;
import com.banglestore.banglestorebackend.util.InputSanitizer;
import com.banglestore.banglestorebackend.util.InputValidator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final ActorContextHelper actorContextHelper;

    public CustomerService(CustomerRepository customerRepository, ActorContextHelper actorContextHelper) {
        this.customerRepository = customerRepository;
        this.actorContextHelper = actorContextHelper;
    }

    @Transactional(readOnly = true)
    public CustomerResponse getProfile(String customerId) {
        Customer customer = findActiveCustomer(customerId);
        return toResponse(customer);
    }

    @Transactional
    public CustomerResponse updateProfile(String customerId, UpdateCustomerProfileRequest request) {
        Customer customer = findActiveCustomer(customerId);

        String name = InputSanitizer.sanitizeSingleLine(request.name());
        String phone = InputSanitizer.normalizePhone(request.phone());
        String addressLine = InputSanitizer.sanitizeSingleLine(request.addressLine());
        String addressLine2 = InputSanitizer.sanitizeSingleLine(request.addressLine2());
        String city = InputSanitizer.sanitizeSingleLine(request.city());
        String state = InputSanitizer.sanitizeSingleLine(request.state());
        String postalCode = InputSanitizer.sanitizeSingleLine(request.postalCode());
        String countryCode = InputSanitizer.normalizeCountryCode(request.countryCode());

        if (!InputValidator.isValidPhone(phone)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a valid mobile number.");
        }
        if (!InputValidator.COUNTRY_CODE.matcher(countryCode).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Country code must be a valid 2-letter ISO code.");
        }

        boolean phoneChanged = !customer.getPhone().equals(phone);
        if (phoneChanged && customerRepository.existsByPhone(phone)) {
            throw new ApiException(HttpStatus.CONFLICT, "This mobile number is already registered.");
        }

        actorContextHelper.setActor("CUSTOMER", customerId);
        customer.setName(name);
        if (phoneChanged) {
            customer.setPhone(phone);
            customer.setPhoneVerified(false);
        }
        customer.setAddressLine(addressLine);
        customer.setAddressLine2((addressLine2 != null && !addressLine2.isBlank()) ? addressLine2 : null);
        customer.setCity(city);
        customer.setState(state);
        customer.setPostalCode(postalCode);
        customer.setCountryCode(countryCode);
        customer = customerRepository.save(customer);

        return toResponse(customer);
    }

    public Customer findActiveCustomer(String customerId) {
        return customerRepository.findById(customerId)
                .filter(c -> "ACTIVE".equals(c.getStatus()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer account not found."));
    }

    public static CustomerResponse toResponse(Customer c) {
        return new CustomerResponse(
                c.getId(),
                c.getName(),
                c.getEmail(),
                c.getPhone(),
                c.isPhoneVerified(),
                c.getAddressLine(),
                c.getAddressLine2(),
                c.getCity(),
                c.getState(),
                c.getPostalCode(),
                c.getCountryCode() == null ? "IN" : c.getCountryCode().trim(),
                c.getStatus(),
                c.getCreatedAt()
        );
    }
}
