package com.banglestore.banglestorebackend.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record AdminDashboardResponse(
        long totalActiveProducts,
        long lowStockProducts,
        long totalActiveCustomers,
        long totalOrders,
        long pendingOrders,
        long paidAndFulfilledOrders,
        BigDecimal confirmedRevenue,
        List<ProductResponse> recentProducts,
        List<OrderResponse> recentOrders
) {
}
