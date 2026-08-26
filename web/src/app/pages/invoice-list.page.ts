import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { InvoiceApi } from '../core/api.service';
import { formatCents, formatDateShort } from '../core/money';
import { STATUS_LABELS, type Invoice } from '../core/models';

@Component({
  selector: 'app-invoice-list',
  imports: [RouterLink],
  template: `
    <header class="head">
      <div>
        <h1>Factures</h1>
        <p class="lead">{{ invoices().length }} facture(s) · {{ outstanding() }} en attente de paiement</p>
      </div>
      <a class="btn btn-primary" routerLink="/invoices/new">Nouvelle facture</a>
    </header>

    @if (loading()) {
      <p class="empty">Chargement…</p>
    } @else if (invoices().length === 0) {
      <div class="empty">
        <p>Aucune facture pour le moment.</p>
        <a class="btn btn-primary btn-sm" routerLink="/invoices/new" style="margin-top:1rem">Créer la première</a>
      </div>
    } @else {
      <div class="card">
        <table data-testid="invoice-table">
          <thead>
            <tr>
              <th>Numéro</th><th>Client</th><th>Échéance</th>
              <th>Statut</th><th class="num">Total TTC</th>
            </tr>
          </thead>
          <tbody>
            @for (invoice of invoices(); track invoice.id) {
              <tr [routerLink]="['/invoices', invoice.id]" class="row">
                <td><code>{{ invoice.number }}</code></td>
                <td>{{ invoice.clientName }}</td>
                <td>
                  {{ date(invoice.dueDate) }}
                  @if (invoice.late) { <span class="badge late">En retard</span> }
                </td>
                <td><span class="badge" [class]="'st-' + invoice.status">{{ label(invoice) }}</span></td>
                <td class="num">{{ money(invoice.totalInclVatCents) }}</td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    }
  `,
  styles: `
    .head { display: flex; justify-content: space-between; align-items: flex-start; gap: 1rem; margin-bottom: 1.5rem; }
    h1 { font-size: 1.5rem; }
    .lead { color: var(--content-muted); font-size: 0.875rem; margin-top: 0.25rem; }
    .row { cursor: pointer; }
    code { font-size: 0.8125rem; color: var(--content-muted); }
    .st-DRAFT { background: var(--surface-muted); color: var(--content-muted); }
    .st-SENT { background: var(--accent-soft); color: var(--accent); }
    .st-PAID { background: var(--success-soft); color: var(--success); }
    .st-CANCELLED { background: var(--surface-muted); color: var(--content-subtle); }
    .late { background: var(--danger-soft); color: var(--danger); margin-left: 0.4rem; }
  `,
})
export class InvoiceListPage {
  private readonly api = inject(InvoiceApi);

  readonly invoices = signal<Invoice[]>([]);
  readonly loading = signal(true);

  readonly money = formatCents;
  readonly date = formatDateShort;

  constructor() {
    this.api.list().subscribe({
      next: (invoices) => {
        this.invoices.set(invoices);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  label(invoice: Invoice): string {
    return STATUS_LABELS[invoice.status];
  }

  outstanding(): number {
    return this.invoices().filter((i) => i.status === 'SENT').length;
  }
}
