import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import type {
  Client,
  ClientRequest,
  DashboardSummary,
  Invoice,
  InvoiceFilters,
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

  /** Les critères absents ne sont pas envoyés : le serveur les neutralise. */
  list(filters: InvoiceFilters = {}) {
    let params = new HttpParams();
    if (filters.status) params = params.set('status', filters.status);
    if (filters.clientId) params = params.set('clientId', filters.clientId);
    if (filters.q?.trim()) params = params.set('q', filters.q.trim());

    return this.http.get<Invoice[]>('/api/invoices', { params });
  }

  get(id: number) {
    return this.http.get<Invoice>(`/api/invoices/${id}`);
  }

  create(body: InvoiceRequest) {
    return this.http.post<Invoice>('/api/invoices', body);
  }

  update(id: number, body: InvoiceRequest) {
    return this.http.put<Invoice>(`/api/invoices/${id}`, body);
  }

  duplicate(id: number) {
    return this.http.post<Invoice>(`/api/invoices/${id}/duplicate`, {});
  }

  /**
   * Le PDF est récupéré en blob, pas via un lien direct : l'endpoint exige
   * l'en-tête Authorization, qu'un `<a href>` n'emporterait pas. Le navigateur
   * ne saurait alors afficher qu'un 401.
   */
  downloadPdf(id: number) {
    return this.http.get(`/api/invoices/${id}/pdf`, { responseType: 'blob' });
  }

  changeStatus(id: number, status: InvoiceStatus) {
    return this.http.patch<Invoice>(`/api/invoices/${id}/status`, { status });
  }

  remove(id: number) {
    return this.http.delete<void>(`/api/invoices/${id}`);
  }
}

@Injectable({ providedIn: 'root' })
export class DashboardApi {
  private readonly http = inject(HttpClient);

  summary() {
    return this.http.get<DashboardSummary>('/api/dashboard');
  }
}
