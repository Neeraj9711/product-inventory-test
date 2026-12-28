package com.inventory.product;

import com.inventory.web.ImportException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class ExcelImportService {

	private static final DateTimeFormatter[] DATE_FORMATS = {
			DateTimeFormatter.ISO_LOCAL_DATE,
			DateTimeFormatter.ofPattern("d/M/uuuu"),
			DateTimeFormatter.ofPattern("d-M-uuuu")
	};

	public List<Product> read(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new ImportException(HttpStatus.BAD_REQUEST, "Choose an Excel file.");
		}
		String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
		if (!name.endsWith(".xlsx") && !name.endsWith(".xls")) {
			throw new ImportException(HttpStatus.BAD_REQUEST, "Only .xls and .xlsx files are accepted.");
		}

		try (InputStream in = file.getInputStream(); Workbook book = WorkbookFactory.create(in)) {
			if (book.getNumberOfSheets() == 0) {
				throw new ImportException(HttpStatus.BAD_REQUEST, "Workbook has no sheets.");
			}
			Sheet sheet = book.getSheetAt(0);
			Row header = sheet.getRow(0);
			if (header == null) {
				throw new ImportException(HttpStatus.BAD_REQUEST, "First row should be the column headers.");
			}

			Map<String, Integer> cols = headerIndex(header);
			DataFormatter formatter = new DataFormatter(Locale.ENGLISH);
			formatter.setUseCachedValuesForFormulaCells(false);
			FormulaEvaluator evaluator = book.getCreationHelper().createFormulaEvaluator();

			List<Product> rows = new ArrayList<>();
			List<String> errors = new ArrayList<>();
			Set<String> seen = new HashSet<>();

			for (int i = 1; i <= sheet.getLastRowNum(); i++) {
				Row row = sheet.getRow(i);
				if (row == null || emptyRow(row, cols)) {
					continue;
				}
				int line = i + 1;
				try {
					Product product = toProduct(row, cols, formatter, evaluator, line);
					String key = product.getSku().toLowerCase(Locale.ROOT) + "|" + product.getPurchaseDate();
					if (!seen.add(key)) {
						errors.add("Row " + line + " repeats " + product.getSku() + " on " + product.getPurchaseDate());
					} else {
						rows.add(product);
					}
				} catch (ImportException ex) {
					errors.add(ex.getMessage());
				}
			}

			if (rows.isEmpty() && errors.isEmpty()) {
				throw new ImportException(HttpStatus.BAD_REQUEST, "No product rows found.");
			}
			if (!errors.isEmpty()) {
				throw new ImportException(HttpStatus.BAD_REQUEST, String.join(". ", errors) + ".");
			}
			return rows;
		} catch (ImportException ex) {
			throw ex;
		} catch (Exception ex) {
			throw new ImportException(HttpStatus.BAD_REQUEST, "Could not read that file as Excel.");
		}
	}

	private Map<String, Integer> headerIndex(Row header) {
		Map<String, Integer> cols = new HashMap<>();
		DataFormatter formatter = new DataFormatter();
		for (Cell cell : header) {
			String label = formatter.formatCellValue(cell).trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
			if (!label.isEmpty()) {
				cols.put(label, cell.getColumnIndex());
			}
		}
		String[] required = {"product sku", "product name", "category", "purchase date", "unit price", "quantity"};
		List<String> missing = new ArrayList<>();
		for (String label : required) {
			if (!cols.containsKey(label)) {
				missing.add(label);
			}
		}
		if (!missing.isEmpty()) {
			throw new ImportException(HttpStatus.BAD_REQUEST, "Missing columns: " + String.join(", ", missing));
		}
		return cols;
	}

	private boolean emptyRow(Row row, Map<String, Integer> cols) {
		for (int index : cols.values()) {
			Cell cell = row.getCell(index);
			if (cell != null && cell.getCellType() != CellType.BLANK) {
				return false;
			}
		}
		return true;
	}

	private Product toProduct(Row row, Map<String, Integer> cols, DataFormatter formatter,
			FormulaEvaluator evaluator, int line) {
		String sku = need(row, cols.get("product sku"), formatter, evaluator, line, "product sku");
		String name = need(row, cols.get("product name"), formatter, evaluator, line, "product name");
		String category = need(row, cols.get("category"), formatter, evaluator, line, "category");
		String dateText = need(row, cols.get("purchase date"), formatter, evaluator, line, "purchase date");
		String priceText = need(row, cols.get("unit price"), formatter, evaluator, line, "unit price");
		String qtyText = need(row, cols.get("quantity"), formatter, evaluator, line, "quantity");

		Product product = new Product();
		product.setSku(sku);
		product.setName(name);
		product.setCategory(category);
		product.setPurchaseDate(parseDate(dateText, line));
		product.setUnitPrice(parsePrice(priceText, line));
		product.setQuantity(parseQty(qtyText, line));
		return product;
	}

	private String need(Row row, int index, DataFormatter formatter, FormulaEvaluator evaluator, int line, String column) {
		String value = cellText(row.getCell(index), formatter, evaluator, line, column);
		if (value.isBlank()) {
			throw new ImportException(HttpStatus.BAD_REQUEST, "Row " + line + ", " + column + " is empty");
		}
		return value;
	}

	private String cellText(Cell cell, DataFormatter formatter, FormulaEvaluator evaluator, int line, String column) {
		if (cell == null || cell.getCellType() == CellType.BLANK) {
			return "";
		}
		try {
			if (cell.getCellType() == CellType.FORMULA) {
				evaluator.evaluateFormulaCell(cell);
				if (cell.getCachedFormulaResultType() == CellType.ERROR) {
					throw new ImportException(HttpStatus.BAD_REQUEST, "Row " + line + ", formula in " + column + " failed");
				}
			}
			if (isDate(cell)) {
				return cell.getLocalDateTimeCellValue().toLocalDate().toString();
			}
			String value = formatter.formatCellValue(cell, evaluator).trim();
			if (value.startsWith("#")) {
				throw new ImportException(HttpStatus.BAD_REQUEST, "Row " + line + ", formula in " + column + " returned " + value);
			}
			return value;
		} catch (ImportException ex) {
			throw ex;
		} catch (RuntimeException ex) {
			throw new ImportException(HttpStatus.BAD_REQUEST, "Row " + line + ", could not read " + column);
		}
	}

	private boolean isDate(Cell cell) {
		CellType type = cell.getCellType() == CellType.FORMULA
				? cell.getCachedFormulaResultType()
				: cell.getCellType();
		return type == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell);
	}

	private LocalDate parseDate(String raw, int line) {
		for (DateTimeFormatter format : DATE_FORMATS) {
			try {
				return LocalDate.parse(raw.trim(), format);
			} catch (DateTimeParseException ignored) {
			}
		}
		throw new ImportException(HttpStatus.BAD_REQUEST, "Row " + line + ", purchase date is not valid: " + raw);
	}

	private BigDecimal parsePrice(String raw, int line) {
		String cleaned = raw.replaceAll("[^0-9.\\-]", "");
		try {
			BigDecimal price = new BigDecimal(cleaned);
			if (price.signum() < 0) {
				throw new ImportException(HttpStatus.BAD_REQUEST, "Row " + line + ", unit price cannot be negative");
			}
			return price.setScale(2, RoundingMode.HALF_UP);
		} catch (ImportException ex) {
			throw ex;
		} catch (RuntimeException ex) {
			throw new ImportException(HttpStatus.BAD_REQUEST, "Row " + line + ", unit price is not a number");
		}
	}

	private int parseQty(String raw, int line) {
		String cleaned = raw.replace(",", "").trim();
		try {
			if (cleaned.contains(".")) {
				BigDecimal number = new BigDecimal(cleaned);
				if (number.stripTrailingZeros().scale() > 0) {
					throw new ImportException(HttpStatus.BAD_REQUEST, "Row " + line + ", quantity must be a whole number");
				}
				cleaned = number.toBigInteger().toString();
			}
			int qty = Integer.parseInt(cleaned);
			if (qty < 0) {
				throw new ImportException(HttpStatus.BAD_REQUEST, "Row " + line + ", quantity cannot be negative");
			}
			return qty;
		} catch (ImportException ex) {
			throw ex;
		} catch (RuntimeException ex) {
			throw new ImportException(HttpStatus.BAD_REQUEST, "Row " + line + ", quantity must be a whole number");
		}
	}
}
