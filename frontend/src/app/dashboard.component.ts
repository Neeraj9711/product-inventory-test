import { Component, OnInit } from '@angular/core';
import { LazyLoadEvent } from 'primeng/api';
import { InventoryService, ProductRow, Summary } from './inventory.service';

@Component({
  selector: 'app-dashboard',
  templateUrl: './dashboard.component.html',
  styleUrls: ['./dashboard.component.css']
})
export class DashboardComponent implements OnInit {
  readonly pageSize = 10;
  items: ProductRow[] = [];
  summary: Summary = { totalProducts: 0, totalValue: 0, averageStockAge: 0 };
  page = 0;
  first = 0;
  total = 0;
  sort = 'purchaseDate';
  direction: 'asc' | 'desc' = 'desc';
  notice = '';
  problem = '';
  uploading = false;
  clearing = false;

  constructor(private api: InventoryService) {}

  ngOnInit() {
    this.loadSummary();
  }

  onLazy(event: LazyLoadEvent) {
    const rows = event.rows || this.pageSize;
    const first = event.first || 0;
    this.first = first;
    this.page = Math.floor(first / rows);
    if (event.sortField) {
      this.sort = event.sortField;
      this.direction = event.sortOrder === -1 ? 'desc' : 'asc';
    }
    this.refresh();
  }

  refresh() {
    this.api.list(this.page, this.pageSize, this.sort, this.direction).subscribe({
      next: (result) => {
        this.items = result.items;
        this.total = result.total;
        this.page = result.page;
      },
      error: () => this.problem = 'Could not load products.'
    });
    this.loadSummary();
  }

  pick(event: Event) {
    const input = event.target as HTMLInputElement;
    const file = input.files && input.files[0];
    input.value = '';
    if (!file) {
      return;
    }
    this.uploading = true;
    this.notice = '';
    this.problem = '';
    this.api.importFile(file).subscribe({
      next: (result) => {
        this.uploading = false;
        this.notice = 'Imported ' + result.imported + ' rows.';
        this.first = 0;
        this.page = 0;
        this.refresh();
      },
      error: (err) => {
        this.uploading = false;
        this.problem = (err && err.error && err.error.message) || 'Import failed.';
      }
    });
  }

  clearAll() {
    if (this.total === 0 || this.clearing) {
      return;
    }
    if (!confirm('Delete all products?')) {
      return;
    }
    this.clearing = true;
    this.notice = '';
    this.problem = '';
    this.api.deleteAll().subscribe({
      next: (result) => {
        this.clearing = false;
        this.notice = 'Removed ' + result.deleted + ' products.';
        this.first = 0;
        this.page = 0;
        this.refresh();
      },
      error: () => {
        this.clearing = false;
        this.problem = 'Delete failed.';
      }
    });
  }

  dateLabel(value: string) {
    const parts = value.split('-');
    if (parts.length !== 3) {
      return value;
    }
    return parts[2] + '/' + parts[1] + '/' + parts[0];
  }

  private loadSummary() {
    this.api.summary().subscribe({
      next: (result) => this.summary = result
    });
  }
}
