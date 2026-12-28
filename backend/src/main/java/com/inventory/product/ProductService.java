package com.inventory.product;

import com.inventory.web.ImportException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class ProductService {

	private static final Set<String> SORTS = Set.of(
			"sku", "name", "category", "purchaseDate", "unitPrice", "quantity", "stockAge");

	private final ProductRepository products;
	private final ExcelImportService excel;

	public ProductService(ProductRepository products, ExcelImportService excel) {
		this.products = products;
		this.excel = excel;
	}

	public PageResult list(int page, int size, String sort, String direction) {
		int safePage = Math.max(page, 0);
		int safeSize = Math.min(Math.max(size, 1), 100);
		String field = SORTS.contains(sort) ? sort : "sku";
		boolean asc = !"desc".equalsIgnoreCase(direction);
		if ("stockAge".equals(field)) {
			field = "purchaseDate";
			asc = !asc;
		}
		Sort.Direction dir = asc ? Sort.Direction.ASC : Sort.Direction.DESC;
		Page<Product> result = products.findAll(PageRequest.of(safePage, safeSize, Sort.by(dir, field)));
		List<ProductView> items = result.getContent().stream().map(this::toView).toList();
		return new PageResult(items, result.getNumber(), result.getSize(), result.getTotalElements());
	}

	public SummaryView summary() {
		List<Product> all = products.findAll();
		if (all.isEmpty()) {
			return new SummaryView(0, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), 0);
		}
		BigDecimal value = BigDecimal.ZERO;
		long ageTotal = 0;
		LocalDate today = LocalDate.now();
		for (Product product : all) {
			value = value.add(product.getUnitPrice().multiply(BigDecimal.valueOf(product.getQuantity())));
			ageTotal += ChronoUnit.DAYS.between(product.getPurchaseDate(), today);
		}
		double average = BigDecimal.valueOf(ageTotal)
				.divide(BigDecimal.valueOf(all.size()), 1, RoundingMode.HALF_UP)
				.doubleValue();
		return new SummaryView(all.size(), value.setScale(2, RoundingMode.HALF_UP), average);
	}

	@Transactional
	public int importFile(MultipartFile file) {
		List<Product> incoming = excel.read(file);
		List<String> clashes = new ArrayList<>();
		for (Product product : incoming) {
			if (products.existsBySkuIgnoreCaseAndPurchaseDate(product.getSku(), product.getPurchaseDate())) {
				clashes.add(product.getSku() + " on " + product.getPurchaseDate());
			}
		}
		if (!clashes.isEmpty()) {
			throw new ImportException(HttpStatus.CONFLICT,
					"Already stored: " + String.join(", ", clashes));
		}
		products.saveAll(incoming);
		return incoming.size();
	}

	@Transactional
	public long deleteAll() {
		long count = products.count();
		products.deleteAllInBatch();
		return count;
	}

	private ProductView toView(Product product) {
		long age = ChronoUnit.DAYS.between(product.getPurchaseDate(), LocalDate.now());
		return new ProductView(
				product.getId(),
				product.getSku(),
				product.getName(),
				product.getCategory(),
				product.getPurchaseDate(),
				product.getUnitPrice(),
				product.getQuantity(),
				age);
	}
}
