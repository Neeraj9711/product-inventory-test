package com.inventory.product;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;

public interface ProductRepository extends JpaRepository<Product, Long> {

	boolean existsBySkuIgnoreCaseAndPurchaseDate(String sku, LocalDate purchaseDate);
}
