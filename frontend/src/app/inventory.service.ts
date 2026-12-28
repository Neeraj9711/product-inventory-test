import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';

export interface ProductRow {
  id: number;
  sku: string;
  name: string;
  category: string;
  purchaseDate: string;
  unitPrice: number;
  quantity: number;
  stockAge: number;
}

export interface ProductPage {
  items: ProductRow[];
  page: number;
  size: number;
  total: number;
}

export interface Summary {
  totalProducts: number;
  totalValue: number;
  averageStockAge: number;
}

@Injectable({ providedIn: 'root' })
export class InventoryService {
  constructor(private http: HttpClient) {}

  list(page: number, size: number, sort: string, direction: string) {
    const params = new HttpParams()
      .set('page', String(page))
      .set('size', String(size))
      .set('sort', sort)
      .set('direction', direction);
    return this.http.get<ProductPage>('/api/products', { params });
  }

  summary() {
    return this.http.get<Summary>('/api/products/summary');
  }

  importFile(file: File) {
    const body = new FormData();
    body.append('file', file);
    return this.http.post<{ imported: number }>('/api/products/import', body);
  }

  deleteAll() {
    return this.http.delete<{ deleted: number }>('/api/products');
  }
}
