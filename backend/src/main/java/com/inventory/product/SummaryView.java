package com.inventory.product;

import java.math.BigDecimal;

public record SummaryView(long totalProducts, BigDecimal totalValue, double averageStockAge) {
}
