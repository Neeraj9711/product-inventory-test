package com.inventory.product;

import java.util.List;

public record PageResult(List<ProductView> items, int page, int size, long total) {
}
