package com.banglestore.banglestorebackend.service;

import com.banglestore.banglestorebackend.dto.request.InitiatePaymentRequest;
import com.banglestore.banglestorebackend.dto.response.PaymentResponse;
import com.banglestore.banglestorebackend.entity.Customer;
import com.banglestore.banglestorebackend.entity.IdempotencyKey;
import com.banglestore.banglestorebackend.entity.Order;
import com.banglestore.banglestorebackend.entity.Payment;
import com.banglestore.banglestorebackend.exception.ApiException;
import com.banglestore.banglestorebackend.repository.CustomerRepository;
import com.banglestore.banglestorebackend.repository.InventoryReservationRepository;
import com.banglestore.banglestorebackend.repository.OrderRepository;
import com.banglestore.banglestorebackend.repository.PaymentRepository;
import com.banglestore.banglestorebackend.util.ActorContextHelper;
import com.banglestore.banglestorebackend.util.IdGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Set;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final Set<String> TERMINAL_PAYMENT_STATUSES =
            Set.of("SUCCESS", "REFUNDED", "REVIEW_REQUIRED", "REFUND_PENDING");

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final CustomerRepository customerRepository;
    private final InventoryReservationRepository reservationRepository;
    private final OrderService orderService;
    private final IdempotencyService idempotencyService;
    private final PaymentGateway paymentGateway;
    private final ActorContextHelper actorContextHelper;
    private final TransactionTemplate txTemplate;

    public PaymentService(
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            CustomerRepository customerRepository,
            InventoryReservationRepository reservationRepository,
            OrderService orderService,
            IdempotencyService idempotencyService,
            PaymentGateway paymentGateway,
            ActorContextHelper actorContextHelper,
            PlatformTransactionManager transactionManager
    ) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.customerRepository = customerRepository;
        this.reservationRepository = reservationRepository;
        this.orderService = orderService;
        this.idempotencyService = idempotencyService;
        this.paymentGateway = paymentGateway;
        this.actorContextHelper = actorContextHelper;
        this.txTemplate = new TransactionTemplate(transactionManager);
    }

    private record PreparedInitiation(
            PaymentResponse cachedResponse,
            IdempotencyKey idemRecord,
            Order orderSnapshot,
            String providerOrderId,
            OffsetDateTime reservationExpiresAt
    ) {
    }

    private record PreparedVerification(
            PaymentResponse terminalResponse,
            String providerOrderId
    ) {
    }

    private record PreparedRefund(
            String orderId,
            String paymentId,
            String providerOrderId,
            BigDecimal amount,
            String previousOrderStatus,
            String previousPaymentStatus
    ) {
    }

    /**
     * Initiates payment without holding DB locks or connections across the external gateway HTTP call.
     */
    public PaymentResponse initiatePayment(String customerId, InitiatePaymentRequest request, String idempotencyKey) {
        PreparedInitiation prep = txTemplate.execute(status -> {
            Customer customer = customerRepository.findById(customerId)
                    .filter(c -> "ACTIVE".equals(c.getStatus()))
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer account not found."));

            String canonicalPayload = "INITIATE:" + request.orderId() + ":" + paymentGateway.providerName();
            IdempotencyService.BeginResult idem = idempotencyService.begin(
                    customer, "PAYMENT_INITIATE", idempotencyKey, canonicalPayload);

            if (idem.cachedResponseJson() != null) {
                return new PreparedInitiation(
                        idempotencyService.deserializeSnapshot(idem.cachedResponseJson(), PaymentResponse.class),
                        null, null, null, null);
            }

            try {
                Order order = orderRepository.findByIdForUpdate(request.orderId())
                        .filter(o -> o.getCustomer().getId().equals(customerId))
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found."));

                if (!"PENDING_PAYMENT".equals(order.getStatus()) && !"PAYMENT_FAILED".equals(order.getStatus())) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Order is not eligible for payment initiation.");
                }

                if (!paymentGateway.isConfigured()) {
                    throw new ApiException(
                            HttpStatus.SERVICE_UNAVAILABLE,
                            "Payment gateway is not configured yet. Configure CASHFREE_APP_ID and CASHFREE_SECRET_KEY."
                    );
                }

                OffsetDateTime expiresAt = orderService.reserveStockForOrder(order);
                actorContextHelper.setActor("CUSTOMER", customerId);
                order.setStatus("PENDING_PAYMENT");
                order = orderRepository.save(order);

                // Initialize customer fields needed by the gateway adapter before closing TX 1.
                Order snapshot = new Order();
                snapshot.setId(order.getId());
                snapshot.setOrderNumber(order.getOrderNumber());
                snapshot.setTotalAmount(order.getTotalAmount());
                snapshot.setDeliveryName(order.getDeliveryName());
                snapshot.setDeliveryPhone(order.getDeliveryPhone());
                Customer cSnap = new Customer();
                cSnap.setId(customer.getId());
                cSnap.setEmail(customer.getEmail());
                snapshot.setCustomer(cSnap);

                String providerOrderId = "CF_" + order.getOrderNumber() + "_" + System.currentTimeMillis();
                return new PreparedInitiation(null, idem.record(), snapshot, providerOrderId, expiresAt);
            } catch (RuntimeException ex) {
                idempotencyService.fail(idem.record());
                throw ex;
            }
        });

        if (prep == null) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to prepare payment initiation.");
        }
        if (prep.cachedResponse() != null) {
            return prep.cachedResponse();
        }

        PaymentGateway.GatewayOrderResult gwResult;
        try {
            gwResult = paymentGateway.createOrder(
                    prep.orderSnapshot(),
                    prep.providerOrderId(),
                    prep.idemRecord().getIdempotencyKeyHash()
            );
        } catch (RuntimeException ex) {
            txTemplate.executeWithoutResult(status -> {
                orderRepository.findByIdForUpdate(prep.orderSnapshot().getId())
                        .ifPresent(o -> orderService.releaseReservations(o.getId(), "RELEASED"));
                idempotencyService.fail(prep.idemRecord());
            });
            throw ex;
        }

        return txTemplate.execute(status -> {
            Order order = orderRepository.findByIdForUpdate(prep.orderSnapshot().getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found."));

            actorContextHelper.setActor("CUSTOMER", customerId);
            Payment payment = new Payment();
            payment.setId(IdGenerator.nextId("PAY"));
            payment.setOrder(order);
            payment.setProvider(paymentGateway.providerName());
            payment.setProviderOrderId(gwResult.providerOrderId());
            payment.setAmount(order.getTotalAmount());
            payment.setCurrency("INR");
            payment.setQrPayload(gwResult.sessionOrPayload());
            payment.setStatus("PENDING");
            payment.setProviderResponse(gwResult.rawResponseJson());
            payment = paymentRepository.save(payment);

            PaymentResponse response = toResponse(payment, order.getOrderNumber(), prep.reservationExpiresAt());
            idempotencyService.complete(prep.idemRecord(), order, response);
            return response;
        });
    }

    /**
     * Queries Cashfree outside DB TX, then reloads and locks Payment FOR UPDATE before mutating state.
     */
    public PaymentResponse verifyPayment(String customerId, String paymentId) {
        PreparedVerification prep = txTemplate.execute(status -> {
            Payment payment = paymentRepository.findById(paymentId)
                    .filter(p -> p.getOrder().getCustomer().getId().equals(customerId))
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment record not found."));

            if (TERMINAL_PAYMENT_STATUSES.contains(payment.getStatus())) {
                return new PreparedVerification(
                        toResponse(payment, payment.getOrder().getOrderNumber(), findReservationExpiry(payment.getOrder().getId())),
                        null);
            }
            return new PreparedVerification(null, payment.getProviderOrderId());
        });

        if (prep == null) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to read payment state.");
        }
        if (prep.terminalResponse() != null) {
            return prep.terminalResponse();
        }

        PaymentGateway.GatewayPaymentStatus gatewayStatus = paymentGateway.fetchOrderStatus(prep.providerOrderId());

        return txTemplate.execute(status -> {
            Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                    .filter(p -> p.getOrder().getCustomer().getId().equals(customerId))
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment record not found."));

            applyVerifiedGatewayState(
                    payment,
                    gatewayStatus.providerPaymentId(),
                    gatewayStatus.status(),
                    gatewayStatus.amount(),
                    gatewayStatus.currency(),
                    gatewayStatus.rawResponseJson()
            );
            return toResponse(payment, payment.getOrder().getOrderNumber(), findReservationExpiry(payment.getOrder().getId()));
        });
    }

    /**
     * Verifies HMAC webhook signature outside DB TX, then applies state transition under row locks.
     */
    public void processWebhook(String rawBody, String signatureHeader, String timestampHeader) {
        PaymentGateway.WebhookEvent event = paymentGateway.parseAndVerifyWebhook(rawBody, signatureHeader, timestampHeader);

        txTemplate.executeWithoutResult(status -> {
            Payment payment = paymentRepository
                    .findByProviderOrderForUpdate(paymentGateway.providerName(), event.providerOrderId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment reference not found."));

            applyVerifiedGatewayState(
                    payment,
                    event.providerPaymentId(),
                    event.status(),
                    event.amount(),
                    event.currency(),
                    event.rawPayload()
            );
        });
    }

    /**
     * Locks Order and Payment and marks REFUND_PENDING before calling Cashfree outside the transaction.
     */
    public PaymentResponse refundOrder(String orderId, String adminId, String reason) {
        PreparedRefund prep = txTemplate.execute(status -> {
            Order order = orderRepository.findByIdForUpdate(orderId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found."));
            Payment payment = paymentRepository.findByOrderIdForUpdate(orderId).stream()
                    .findFirst()
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No payment record found for this order."));

            if (!"SUCCESS".equals(payment.getStatus()) && !"REVIEW_REQUIRED".equals(payment.getStatus())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Only paid or review-required payments can be refunded.");
            }

            String prevOrderStatus = order.getStatus();
            String prevPaymentStatus = payment.getStatus();

            actorContextHelper.setActor("ADMIN", adminId);
            payment.setStatus("REFUND_PENDING");
            paymentRepository.save(payment);
            order.setStatus("REFUND_PENDING");
            orderRepository.save(order);

            return new PreparedRefund(
                    order.getId(),
                    payment.getId(),
                    payment.getProviderOrderId(),
                    payment.getAmount(),
                    prevOrderStatus,
                    prevPaymentStatus
            );
        });

        if (prep == null) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to initiate refund.");
        }

        String refundId = IdGenerator.nextId("RFD");
        try {
            paymentGateway.initiateRefund(prep.providerOrderId(), refundId, prep.amount(), reason);
        } catch (RuntimeException ex) {
            txTemplate.executeWithoutResult(status -> {
                actorContextHelper.setActor("ADMIN", adminId);
                orderRepository.findByIdForUpdate(prep.orderId()).ifPresent(o -> {
                    o.setStatus(prep.previousOrderStatus());
                    orderRepository.save(o);
                });
                paymentRepository.findByIdForUpdate(prep.paymentId()).ifPresent(p -> {
                    p.setStatus(prep.previousPaymentStatus());
                    paymentRepository.save(p);
                });
            });
            throw ex;
        }

        return txTemplate.execute(status -> {
            actorContextHelper.setActor("ADMIN", adminId);
            Order order = orderRepository.findByIdForUpdate(prep.orderId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found."));
            Payment payment = paymentRepository.findByIdForUpdate(prep.paymentId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Payment record not found."));

            payment.setStatus("REFUNDED");
            payment = paymentRepository.save(payment);
            order.setStatus("REFUNDED");
            orderRepository.save(order);
            return toResponse(payment, order.getOrderNumber(), null);
        });
    }

    private void applyVerifiedGatewayState(
            Payment payment,
            String providerPaymentId,
            String gatewayStatus,
            BigDecimal gatewayAmount,
            String gatewayCurrency,
            String rawPayload
    ) {
        // Idempotent & out-of-order protection: terminal/review states are never overwritten by late events.
        if (TERMINAL_PAYMENT_STATUSES.contains(payment.getStatus())) {
            return;
        }

        actorContextHelper.setActor("SYSTEM", null);
        Order order = orderRepository.findByIdForUpdate(payment.getOrder().getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Associated order not found."));

        if ("SUCCESS".equals(gatewayStatus)) {
            if (!"INR".equalsIgnoreCase(gatewayCurrency)
                    || gatewayAmount == null
                    || gatewayAmount.compareTo(payment.getAmount()) != 0) {
                // Commit REVIEW_REQUIRED + REFUND_PENDING (do NOT throw and roll back!).
                log.warn("Payment amount or currency mismatch flagged for manual review [paymentId={}].", payment.getId());
                payment.setProviderPaymentId(providerPaymentId);
                payment.setStatus("REVIEW_REQUIRED");
                payment.setProviderResponse(rawPayload);
                paymentRepository.save(payment);
                order.setStatus("REFUND_PENDING");
                orderRepository.save(order);
                return;
            }

            // Handle late payment success after order reservation expired.
            if ("EXPIRED".equals(order.getStatus()) || "CANCELLED".equals(order.getStatus())) {
                try {
                    orderService.reserveStockForOrder(order);
                } catch (ApiException stockEx) {
                    payment.setProviderPaymentId(providerPaymentId);
                    payment.setStatus("REVIEW_REQUIRED");
                    payment.setPaidAt(OffsetDateTime.now());
                    payment.setProviderResponse(rawPayload);
                    paymentRepository.save(payment);
                    order.setStatus("REFUND_PENDING");
                    orderRepository.save(order);
                    return;
                }
            }

            payment.setProviderPaymentId(providerPaymentId);
            payment.setStatus("SUCCESS");
            payment.setPaidAt(OffsetDateTime.now());
            payment.setProviderResponse(rawPayload);
            paymentRepository.save(payment);

            orderService.confirmReservations(order.getId());
            orderService.markCartConvertedForOrder(order);
            order.setStatus("PAID");
            orderRepository.save(order);
        } else if ("FAILED".equals(gatewayStatus) || "EXPIRED".equals(gatewayStatus)) {
            payment.setStatus(gatewayStatus);
            payment.setProviderResponse(rawPayload);
            paymentRepository.save(payment);

            orderService.releaseReservations(order.getId(), "EXPIRED".equals(gatewayStatus) ? "EXPIRED" : "RELEASED");
            if ("PENDING_PAYMENT".equals(order.getStatus())) {
                order.setStatus("EXPIRED".equals(gatewayStatus) ? "EXPIRED" : "PAYMENT_FAILED");
                orderRepository.save(order);
            }
        }
    }

    private OffsetDateTime findReservationExpiry(String orderId) {
        return reservationRepository.findByOrderIdAndStatus(orderId, "ACTIVE").stream()
                .map(r -> r.getExpiresAt())
                .findFirst()
                .orElse(null);
    }

    public static PaymentResponse toResponse(Payment p, String orderNumber, OffsetDateTime reservationExpiresAt) {
        return new PaymentResponse(
                p.getId(),
                p.getOrder().getId(),
                orderNumber,
                p.getProvider(),
                p.getProviderOrderId(),
                p.getProviderPaymentId(),
                p.getAmount(),
                p.getCurrency() == null ? "INR" : p.getCurrency().trim(),
                p.getQrPayload(),
                p.getStatus(),
                p.getPaidAt(),
                reservationExpiresAt,
                p.getCreatedAt()
        );
    }
}
