package com.inventory.product;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ProductView(
		Long id,
		String sku,
		String name,
		String category,
		LocalDate purchaseDate,
		BigDecimal unitPrice,
		int quantity,
		long stockAge
) {
}
