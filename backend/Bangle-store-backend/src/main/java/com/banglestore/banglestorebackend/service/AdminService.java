package com.banglestore.banglestorebackend.service;

import com.banglestore.banglestorebackend.dto.response.*;
import com.banglestore.banglestorebackend.entity.Order;
import com.banglestore.banglestorebackend.exception.ApiException;
import com.banglestore.banglestorebackend.repository.*;
import com.banglestore.banglestorebackend.util.ActorContextHelper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AdminService {

    private static final Map<String, Set<String>> ALLOWED_ORDER_TRANSITIONS = Map.of(
            "PENDING_PAYMENT", Set.of("CANCELLED"),
            "PAID", Set.of("PROCESSING", "PACKED", "REFUND_PENDING"),
            "PROCESSING", Set.of("PACKED", "SHIPPED", "REFUND_PENDING"),
            "PACKED", Set.of("SHIPPED", "REFUND_PENDING"),
            "SHIPPED", Set.of("DELIVERED"),
            "DELIVERED", Set.of("REFUND_PENDING")
    );

    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final AuditLogRepository auditLogRepository;
    private final OrderService orderService;
    private final ActorContextHelper actorContextHelper;

    public AdminService(
            ProductRepository productRepository,
            CustomerRepository customerRepository,
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            AuditLogRepository auditLogRepository,
            OrderService orderService,
            ActorContextHelper actorContextHelper
    ) {
        this.productRepository = productRepository;
        this.customerRepository = customerRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.auditLogRepository = auditLogRepository;
        this.orderService = orderService;
        this.actorContextHelper = actorContextHelper;
    }

    @Transactional(readOnly = true)
    public AdminDashboardResponse getDashboard() {
        long activeProducts = productRepository.countByStatus("ACTIVE");
        long lowStock = productRepository.countByStatusAndStockQuantityLessThanEqual("ACTIVE", 5);
        long activeCustomers = customerRepository.countByStatus("ACTIVE");
        long totalOrders = orderRepository.count();
        long pendingOrders = orderRepository.countByStatusIn(List.of("PENDING_PAYMENT", "PAID", "PROCESSING", "PACKED"));
        long paidAndFulfilled = orderRepository.countByStatusIn(List.of("PAID", "PROCESSING", "PACKED", "SHIPPED", "DELIVERED"));
        BigDecimal confirmedRevenue = orderRepository.sumConfirmedRevenue();

        List<ProductResponse> recentProducts = productRepository
                .findTop5ByStatusOrderByCreatedAtDesc("ACTIVE").stream()
                .map(ProductService::toResponse)
                .toList();

        List<OrderResponse> recentOrders = orderRepository
                .findAllByOrderByCreatedAtDesc(PageRequest.of(0, 6))
                .map(orderService::toResponse)
                .getContent();

        return new AdminDashboardResponse(
                activeProducts,
                lowStock,
                activeCustomers,
                totalOrders,
                pendingOrders,
                paidAndFulfilled,
                confirmedRevenue,
                recentProducts,
                recentOrders
        );
    }

    @Transactional(readOnly = true)
    public Page<CustomerResponse> listCustomers(int page, int size) {
        return customerRepository
                .findByStatusNotOrderByCreatedAtDesc("DELETED", PageRequest.of(page, size))
                .map(CustomerService::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<OrderResponse> listOrders(String status, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        Page<Order> orders = (status != null && !status.isBlank())
                ? orderRepository.findByStatusOrderByCreatedAtDesc(status.trim().toUpperCase(), pageable)
                : orderRepository.findAllByOrderByCreatedAtDesc(pageable);
        return orders.map(orderService::toResponse);
    }

    @Transactional
    public OrderResponse updateOrderStatus(String orderId, String targetStatus, String adminId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found."));

        Set<String> allowed = ALLOWED_ORDER_TRANSITIONS.getOrDefault(order.getStatus(), Set.of());
        if (!allowed.contains(targetStatus)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Transition from " + order.getStatus() + " to " + targetStatus + " is not permitted."
            );
        }

        actorContextHelper.setActor("ADMIN", adminId);
        if ("CANCELLED".equals(targetStatus)) {
            orderService.releaseReservations(order.getId(), "RELEASED");
        }
        order.setStatus(targetStatus);
        order = orderRepository.save(order);
        return orderService.toResponse(order);
    }

    @Transactional(readOnly = true)
    public Page<PaymentResponse> listPayments(int page, int size) {
        return paymentRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(page, size))
                .map(p -> PaymentService.toResponse(p, p.getOrder().getOrderNumber(), null));
    }

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> listAuditLogs(String tableName, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        var logs = (tableName != null && !tableName.isBlank())
                ? auditLogRepository.findByTableNameOrderByChangedAtDesc(tableName.trim().toLowerCase(), pageable)
                : auditLogRepository.findAllByOrderByChangedAtDesc(pageable);

        return logs.map(l -> new AuditLogResponse(
                l.getId(),
                l.getTableName(),
                l.getRecordId(),
                l.getAction(),
                l.getChangedByType(),
                l.getChangedById(),
                l.getChangedAt(),
                l.getOldValues(),
                l.getNewValues()
        ));
    }
}
