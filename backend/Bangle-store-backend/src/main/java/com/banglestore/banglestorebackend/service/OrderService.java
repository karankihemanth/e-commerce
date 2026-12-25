package com.banglestore.banglestorebackend.service;

import com.banglestore.banglestorebackend.dto.request.CreateOrderRequest;
import com.banglestore.banglestorebackend.dto.response.CartResponse;
import com.banglestore.banglestorebackend.dto.response.OrderItemResponse;
import com.banglestore.banglestorebackend.dto.response.OrderResponse;
import com.banglestore.banglestorebackend.entity.*;
import com.banglestore.banglestorebackend.exception.ApiException;
import com.banglestore.banglestorebackend.repository.*;
import com.banglestore.banglestorebackend.util.ActorContextHelper;
import com.banglestore.banglestorebackend.util.IdGenerator;
import com.banglestore.banglestorebackend.util.InputSanitizer;
import com.banglestore.banglestorebackend.util.InputValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductRepository productRepository;
    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final CustomerRepository customerRepository;
    private final PaymentRepository paymentRepository;
    private final InventoryReservationRepository reservationRepository;
    private final CartService cartService;
    private final ActorContextHelper actorContextHelper;
    private final int reservationMinutes;

    public OrderService(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            ProductRepository productRepository,
            CartRepository cartRepository,
            CartItemRepository cartItemRepository,
            CustomerRepository customerRepository,
            PaymentRepository paymentRepository,
            InventoryReservationRepository reservationRepository,
            CartService cartService,
            ActorContextHelper actorContextHelper,
            @Value("${app.inventory.reservation-minutes:5}") int reservationMinutes
    ) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.productRepository = productRepository;
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.customerRepository = customerRepository;
        this.paymentRepository = paymentRepository;
        this.reservationRepository = reservationRepository;
        this.cartService = cartService;
        this.actorContextHelper = actorContextHelper;
        this.reservationMinutes = reservationMinutes;
    }

    @Transactional
    public OrderResponse createOrderFromCart(String customerId, CreateOrderRequest request) {
        Customer customer = customerRepository.findById(customerId)
                .filter(c -> "ACTIVE".equals(c.getStatus()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer account not found."));

        Cart cart = cartService.getActiveCustomerCart(customerId);
        if (cart == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Your shopping bag is empty.");
        }

        if (orderRepository.existsByCartIdAndStatus(cart.getId(), "PENDING_PAYMENT")) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "You already have an order awaiting payment. Complete or cancel it from My Orders before placing another."
            );
        }

        List<CartItem> cartItems = cartService.getActiveCartItems(cart.getId());
        if (cartItems.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Your shopping bag is empty.");
        }

        CartResponse summary = cartService.buildResponse(cart, null);
        if (summary.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "No active bangle designs remain in your bag.");
        }

        for (CartItem ci : cartItems) {
            Product product = ci.getProduct();
            if (!"ACTIVE".equals(product.getStatus())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, product.getName() + " is no longer available.");
            }
            if (product.getStockQuantity() < ci.getQuantity()) {
                throw new ApiException(HttpStatus.CONFLICT, "Insufficient stock for " + product.getName() + ".");
            }
        }

        String deliveryName = fallback(InputSanitizer.sanitizeSingleLine(request.deliveryName()), customer.getName());
        String deliveryPhone = fallback(InputSanitizer.normalizePhone(request.deliveryPhone()), customer.getPhone());
        String addressLine = fallback(InputSanitizer.sanitizeSingleLine(request.deliveryAddressLine()), customer.getAddressLine());
        String addressLine2 = request.deliveryAddressLine2() != null
                ? blankToNull(InputSanitizer.sanitizeSingleLine(request.deliveryAddressLine2()))
                : customer.getAddressLine2();
        String city = fallback(InputSanitizer.sanitizeSingleLine(request.deliveryCity()), customer.getCity());
        String state = fallback(InputSanitizer.sanitizeSingleLine(request.deliveryState()), customer.getState());
        String postalCode = fallback(InputSanitizer.sanitizeSingleLine(request.deliveryPostalCode()), customer.getPostalCode());
        String countryCode = InputSanitizer.normalizeCountryCode(
                fallback(request.deliveryCountryCode(), customer.getCountryCode()));

        if (!InputValidator.isValidPhone(deliveryPhone)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Valid delivery phone number is required.");
        }
        if (addressLine == null || city == null || state == null || postalCode == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Complete delivery address is required.");
        }

        actorContextHelper.setActor("CUSTOMER", customerId);

        Order order = new Order();
        order.setId(IdGenerator.nextId("ORD"));
        order.setOrderNumber(IdGenerator.nextOrderNumber());
        order.setCustomer(customer);
        order.setCart(cart);
        order.setSubtotal(summary.subtotal());
        order.setDeliveryFee(summary.deliveryFee());
        order.setDiscountAmount(summary.discountAmount());
        order.setTotalAmount(summary.totalAmount());
        order.setDeliveryName(deliveryName);
        order.setDeliveryPhone(deliveryPhone);
        order.setDeliveryAddressLine(addressLine);
        order.setDeliveryAddressLine2(addressLine2);
        order.setDeliveryCity(city);
        order.setDeliveryState(state);
        order.setDeliveryPostalCode(postalCode);
        order.setDeliveryCountryCode(countryCode);
        order.setStatus("PENDING_PAYMENT");
        order = orderRepository.save(order);

        for (CartItem ci : cartItems) {
            Product product = ci.getProduct();
            if (!"ACTIVE".equals(product.getStatus())) {
                continue;
            }
            OrderItem oi = new OrderItem();
            oi.setId(IdGenerator.nextId("OIT"));
            oi.setOrder(order);
            oi.setProduct(product);
            oi.setProductName(product.getName());
            oi.setUnitPrice(product.getPrice());
            oi.setQuantity(ci.getQuantity());
            oi.setStatus("ACTIVE");
            orderItemRepository.save(oi);
        }

        return toResponse(order);
    }

    /**
     * Atomically decrements available-to-sell stock using JPA version check
     * and creates 5-minute inventory_reservations rows.
     */
    @Transactional
    public OffsetDateTime reserveStockForOrder(Order order) {
        List<InventoryReservation> existingActive = reservationRepository.findByOrderIdAndStatus(order.getId(), "ACTIVE");
        OffsetDateTime now = OffsetDateTime.now();
        if (!existingActive.isEmpty() && existingActive.stream().allMatch(r -> r.getExpiresAt().isAfter(now))) {
            return existingActive.get(0).getExpiresAt();
        }

        // Release any expired rows before attempting fresh reservation.
        if (!existingActive.isEmpty()) {
            releaseReservations(order.getId(), "EXPIRED");
        }

        actorContextHelper.setActor("SYSTEM", null);
        OffsetDateTime expiresAt = now.plusMinutes(reservationMinutes);
        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId());

        for (OrderItem item : items) {
            boolean reserved = false;
            for (int attempt = 0; attempt < 3; attempt++) {
                Product product = productRepository.findById(item.getProduct().getId())
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Product no longer exists."));
                if (!"ACTIVE".equals(product.getStatus())) {
                    throw new ApiException(HttpStatus.CONFLICT, product.getName() + " is no longer available.");
                }
                if (product.getStockQuantity() < item.getQuantity()) {
                    throw new ApiException(HttpStatus.CONFLICT, "Insufficient stock for " + product.getName() + ".");
                }
                int updated = productRepository.atomicReserveStock(
                        product.getId(), item.getQuantity(), product.getVersion());
                if (updated == 1) {
                    reserved = true;
                    break;
                }
            }
            if (!reserved) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "High demand on " + item.getProductName() + ". Please retry checkout."
                );
            }

            InventoryReservation reservation = reservationRepository.findByOrderId(order.getId()).stream()
                    .filter(r -> r.getProduct().getId().equals(item.getProduct().getId()))
                    .findFirst()
                    .orElseGet(() -> {
                        InventoryReservation created = new InventoryReservation();
                        created.setId(IdGenerator.nextId("RSV"));
                        created.setOrder(order);
                        created.setProduct(item.getProduct());
                        return created;
                    });
            reservation.setQuantity(item.getQuantity());
            reservation.setExpiresAt(expiresAt);
            reservation.setResolvedAt(null);
            reservation.setStatus("ACTIVE");
            reservationRepository.save(reservation);
        }

        return expiresAt;
    }

    @Transactional
    public void confirmReservations(String orderId) {
        actorContextHelper.setActor("SYSTEM", null);
        OffsetDateTime now = OffsetDateTime.now();
        List<InventoryReservation> active = reservationRepository.findByOrderIdAndStatus(orderId, "ACTIVE");
        for (InventoryReservation r : active) {
            r.setStatus("CONFIRMED");
            r.setResolvedAt(now);
            reservationRepository.save(r);
        }
    }

    @Transactional
    public void releaseReservations(String orderId, String targetStatus) {
        actorContextHelper.setActor("SYSTEM", null);
        OffsetDateTime now = OffsetDateTime.now();
        List<InventoryReservation> active = reservationRepository.findByOrderIdAndStatus(orderId, "ACTIVE");
        for (InventoryReservation r : active) {
            productRepository.restoreStock(r.getProduct().getId(), r.getQuantity());
            r.setStatus(targetStatus);
            r.setResolvedAt(now);
            reservationRepository.save(r);
        }
    }

    @Transactional
    public void markCartConvertedForOrder(Order order) {
        if (order.getCart() == null) {
            return;
        }
        actorContextHelper.setActor("SYSTEM", null);
        Cart cart = cartRepository.findById(order.getCart().getId()).orElse(null);
        if (cart == null || !"ACTIVE".equals(cart.getStatus())) {
            return;
        }
        Map<String, Integer> purchasedQtyByProduct = orderItemRepository
                .findByOrderIdOrderByCreatedAtAsc(order.getId()).stream()
                .collect(Collectors.toMap(
                        oi -> oi.getProduct().getId(),
                        OrderItem::getQuantity,
                        Integer::sum
                ));
        List<CartItem> items = cartItemRepository.findActiveByCartId(cart.getId());
        int remainingActive = 0;
        for (CartItem ci : items) {
            Integer purchased = purchasedQtyByProduct.get(ci.getProduct().getId());
            if (purchased == null || purchased <= 0) {
                remainingActive++;
                continue;
            }
            int leftover = ci.getQuantity() - purchased;
            if (leftover <= 0) {
                ci.setStatus("DELETED");
            } else {
                ci.setQuantity(leftover);
                remainingActive++;
            }
            cartItemRepository.save(ci);
        }
        if (remainingActive == 0) {
            cart.setStatus("CONVERTED");
            cartRepository.save(cart);
        }
    }

    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void expireStaleReservations() {
        OffsetDateTime now = OffsetDateTime.now();
        List<InventoryReservation> expired = reservationRepository.findExpiredActive(now);
        if (expired.isEmpty()) {
            return;
        }
        Set<String> orderIds = expired.stream()
                .map(r -> r.getOrder().getId())
                .collect(Collectors.toCollection(LinkedHashSet::new));

        actorContextHelper.setActor("SYSTEM", null);
        for (String orderId : orderIds) {
            Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
            if (order == null) {
                continue;
            }
            if (!"PENDING_PAYMENT".equals(order.getStatus()) && !"PAYMENT_FAILED".equals(order.getStatus())) {
                continue;
            }
            boolean stillExpired = reservationRepository.findByOrderIdAndStatus(orderId, "ACTIVE").stream()
                    .anyMatch(r -> r.getExpiresAt().isBefore(now));
            if (!stillExpired) {
                continue;
            }
            releaseReservations(orderId, "EXPIRED");
            if ("PENDING_PAYMENT".equals(order.getStatus())) {
                order.setStatus("EXPIRED");
                orderRepository.save(order);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> listCustomerOrders(String customerId) {
        return orderRepository.findByCustomerIdOrderByCreatedAtDesc(customerId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getCustomerOrder(String customerId, String orderId) {
        Order order = orderRepository.findByIdAndCustomerId(orderId, customerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found."));
        return toResponse(order);
    }

    @Transactional
    public OrderResponse cancelCustomerOrder(String customerId, String orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .filter(o -> o.getCustomer().getId().equals(customerId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found."));

        if (!"PENDING_PAYMENT".equals(order.getStatus()) && !"PAYMENT_FAILED".equals(order.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only unpaid orders can be cancelled by customers.");
        }

        actorContextHelper.setActor("CUSTOMER", customerId);
        releaseReservations(order.getId(), "RELEASED");
        order.setStatus("CANCELLED");
        order = orderRepository.save(order);
        return toResponse(order);
    }

    public OrderResponse toResponse(Order order) {
        List<OrderItemResponse> itemDtos = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId()).stream()
                .map(i -> new OrderItemResponse(
                        i.getId(),
                        i.getProduct().getId(),
                        i.getProductName(),
                        i.getUnitPrice(),
                        i.getQuantity(),
                        i.getLineTotal()
                ))
                .toList();
        Payment latestPayment = paymentRepository.findTopByOrderIdOrderByCreatedAtDesc(order.getId()).orElse(null);
        String latestPaymentId = latestPayment != null ? latestPayment.getId() : null;
        String paymentStatus = latestPayment != null ? latestPayment.getStatus() : null;

        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomer().getId(),
                order.getSubtotal(),
                order.getDeliveryFee(),
                order.getDiscountAmount(),
                order.getTotalAmount(),
                order.getDeliveryName(),
                order.getDeliveryPhone(),
                order.getDeliveryAddressLine(),
                order.getDeliveryAddressLine2(),
                order.getDeliveryCity(),
                order.getDeliveryState(),
                order.getDeliveryPostalCode(),
                order.getDeliveryCountryCode() == null ? "IN" : order.getDeliveryCountryCode().trim(),
                order.getStatus(),
                latestPaymentId,
                paymentStatus,
                itemDtos,
                order.getCreatedAt(),
                order.getUpdatedAt()
        );
    }

    private String fallback(String candidate, String defaultValue) {
        return (candidate != null && !candidate.isBlank()) ? candidate : defaultValue;
    }

    private String blankToNull(String value) {
        return (value != null && !value.isBlank()) ? value : null;
    }
}
