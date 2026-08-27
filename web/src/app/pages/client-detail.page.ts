import { Component, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ClientApi, InvoiceApi } from '../core/api.service';
import { formatCents, formatDateShort } from '../core/money';
import { STATUS_LABELS, type Client, type Invoice } from '../core/models';
import { SkeletonRowsComponent } from '../shared/skeleton.component';

@Component({
  selector: 'app-client-detail',
  imports: [RouterLink, SkeletonRowsComponent],
  template: `
    <a class="back" routerLink="/clients">← Retour aux clients</a>

    @if (client(); as c) {
      <header class="page-head">
        <div>
          <h1>{{ c.name }}</h1>
          <p class="lead">
            {{ c.city || 'Ville non renseignée' }}
            @if (c.siret) { · SIRET {{ c.siret }} }
            @if (c.email) { · {{ c.email }} }
          </p>
        </div>
        <a class="btn btn-primary" [routerLink]="['/invoices/new']" [queryParams]="{ clientId: c.id }">
          Facturer ce client
        </a>
      </header>

      <section class="kpis">
        <div class="card kpi">
          <p class="label">Factures</p>
          <p class="value" data-testid="client-invoice-count">{{ invoices().length }}</p>
        </div>
        <div class="card kpi">
          <p class="label">Total facturé</p>
          <p class="value">{{ money(totalInvoiced()) }}</p>
          <p class="sub">hors brouillons et annulations</p>
        </div>
        <div class="card kpi" [class.alert]="unpaid() > 0">
          <p class="label">Reste à encaisser</p>
          <p class="value">{{ money(unpaid()) }}</p>
        </div>
      </section>

      <h2 class="section">Historique</h2>
      <div class="card">
        @if (loading()) {
          <app-skeleton-rows [count]="3" />
        } @else if (invoices().length === 0) {
          <p class="empty" style="border:none">Aucune facture pour ce client.</p>
        } @else {
          <table data-testid="client-invoices">
            <thead>
              <tr><th>Numéro</th><th>Émission</th><th>Statut</th><th class="num">Total TTC</th></tr>
            </thead>
            <tbody>
              @for (inv of invoices(); track inv.id) {
                <tr [routerLink]="['/invoices', inv.id]" class="row">
                  <td><code>{{ inv.number }}</code></td>
                  <td>{{ date(inv.issueDate) }}</td>
                  <td>
                    <span class="badge" [class]="'st-' + inv.status">{{ label(inv) }}</span>
                    @if (inv.late) { <span class="badge late">En retard</span> }
                  </td>
                  <td class="num">{{ money(inv.totalInclVatCents) }}</td>
                </tr>
              }
            </tbody>
          </table>
        }
      </div>
    }
  `,
  styles: `
    .back { display: inline-block; margin-bottom: 1rem; color: var(--content-muted); text-decoration: none; font-size: 0.875rem; }
    .back:hover { color: var(--content); }
    .section { font-size: 0.8rem; text-transform: uppercase; letter-spacing: 0.05em; color: var(--content-subtle); margin: 1.5rem 0 0.75rem; }
    .row { cursor: pointer; }
    code { font-size: 0.8125rem; color: var(--content-muted); }
  `,
})
export class ClientDetailPage {
  private readonly clientApi = inject(ClientApi);
  private readonly invoiceApi = inject(InvoiceApi);

  readonly id = input.required<string>();
  readonly client = signal<Client | null>(null);
  readonly invoices = signal<Invoice[]>([]);
  readonly loading = signal(true);

  readonly money = formatCents;
  readonly date = formatDateShort;

  ngOnInit(): void {
    const id = Number(this.id());
    this.clientApi.get(id).subscribe((client) => this.client.set(client));
    this.invoiceApi.list({ clientId: id }).subscribe({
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

  /** Brouillons et annulations exclus : ils ne représentent aucune créance. */
  totalInvoiced(): number {
    return this.invoices()
      .filter((i) => i.status === 'SENT' || i.status === 'PAID')
      .reduce((sum, i) => sum + i.totalInclVatCents, 0);
  }

  unpaid(): number {
    return this.invoices()
      .filter((i) => i.status === 'SENT')
      .reduce((sum, i) => sum + i.totalInclVatCents, 0);
  }
}
