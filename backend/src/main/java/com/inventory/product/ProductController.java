package com.inventory.product;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/products")
public class ProductController {

	private final ProductService products;

	public ProductController(ProductService products) {
		this.products = products;
	}

	@GetMapping
	public PageResult list(
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "10") int size,
			@RequestParam(defaultValue = "sku") String sort,
			@RequestParam(defaultValue = "asc") String direction) {
		return products.list(page, size, sort, direction);
	}

	@GetMapping("/summary")
	public SummaryView summary() {
		return products.summary();
	}

	@PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public Map<String, Integer> importExcel(@RequestParam("file") MultipartFile file) {
		return Map.of("imported", products.importFile(file));
	}

	@DeleteMapping
	public Map<String, Long> deleteAll() {
		return Map.of("deleted", products.deleteAll());
	}
}
