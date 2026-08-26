import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import type {
  Client,
  ClientRequest,
  Invoice,
  InvoiceRequest,
  InvoiceStatus,
} from './models';

@Injectable({ providedIn: 'root' })
export class ClientApi {
  private readonly http = inject(HttpClient);

  list() {
    return this.http.get<Client[]>('/api/clients');
  }

  get(id: number) {
    return this.http.get<Client>(`/api/clients/${id}`);
  }

  create(body: ClientRequest) {
    return this.http.post<Client>('/api/clients', body);
  }

  update(id: number, body: ClientRequest) {
    return this.http.put<Client>(`/api/clients/${id}`, body);
  }

  remove(id: number) {
    return this.http.delete<void>(`/api/clients/${id}`);
  }
}

@Injectable({ providedIn: 'root' })
export class InvoiceApi {
  private readonly http = inject(HttpClient);

  list() {
    return this.http.get<Invoice[]>('/api/invoices');
  }

  get(id: number) {
    return this.http.get<Invoice>(`/api/invoices/${id}`);
  }

  create(body: InvoiceRequest) {
    return this.http.post<Invoice>('/api/invoices', body);
  }

  changeStatus(id: number, status: InvoiceStatus) {
    return this.http.patch<Invoice>(`/api/invoices/${id}/status`, { status });
  }

  remove(id: number) {
    return this.http.delete<void>(`/api/invoices/${id}`);
  }
}
