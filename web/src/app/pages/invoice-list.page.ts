import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { InvoiceApi } from '../core/api.service';
import { formatCents, formatDateShort } from '../core/money';
import { STATUS_LABELS, type Invoice, type InvoiceStatus } from '../core/models';
import { SkeletonRowsComponent } from '../shared/skeleton.component';

const STATUSES: InvoiceStatus[] = ['DRAFT', 'SENT', 'PAID', 'CANCELLED'];

@Component({
  selector: 'app-invoice-list',
  imports: [RouterLink, FormsModule, SkeletonRowsComponent],
  template: `
    <header class="page-head">
      <div>
        <h1>Factures</h1>
        <p class="lead">{{ summary() }}</p>
      </div>
      <a class="btn btn-primary" routerLink="/invoices/new">Nouvelle facture</a>
    </header>

    <div class="filters">
      <!--
        Les filtres vivent dans l'URL : une vue filtrée se partage, se met en
        favori et revient avec le bouton précédent.
      -->
      <form class="search" (ngSubmit)="applySearch()">
        <input class="input" type="search" name="q" [(ngModel)]="term"
               placeholder="Rechercher un numéro ou un client…"
               aria-label="Rechercher une facture" data-testid="invoice-search" />
        <button class="btn" type="submit">Rechercher</button>
      </form>

      <div class="chips">
        <button class="chip" type="button" [attr.aria-pressed]="!status()"
                (click)="setStatus(null)" data-testid="filter-all">Toutes</button>
        @for (s of statuses; track s) {
          <button class="chip" type="button" [attr.aria-pressed]="status() === s"
                  [attr.data-testid]="'filter-' + s" (click)="setStatus(s)">
            {{ labelOf(s) }}
          </button>
        }
      </div>
    </div>

    <div class="card">
      @if (loading()) {
        <app-skeleton-rows [count]="4" />
      } @else if (invoices().length === 0) {
        <p class="empty" style="border:none" data-testid="invoice-empty">
          @if (status() || term) { Aucune facture ne correspond à ce filtre. }
          @else { Aucune facture pour le moment. }
        </p>
      } @else {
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
      }
    </div>
  `,
  styles: `
    .filters { display: grid; gap: 0.75rem; margin-bottom: 1.1rem; }
    .search { display: flex; gap: 0.5rem; }
    .search .input { max-width: 26rem; }
    .row { cursor: pointer; }
    code { font-size: 0.8125rem; color: var(--content-muted); }
    @media (max-width: 640px) { .search .input { max-width: none; } }
  `,
})
export class InvoiceListPage {
  private readonly api = inject(InvoiceApi);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly invoices = signal<Invoice[]>([]);
  readonly loading = signal(true);
  readonly status = signal<InvoiceStatus | null>(null);

  readonly statuses = STATUSES;
  readonly money = formatCents;
  readonly date = formatDateShort;

  term = '';

  constructor() {
    // Relit les paramètres à chaque navigation, y compris via le bouton précédent.
    this.route.queryParamMap.subscribe((params) => {
      const status = params.get('status') as InvoiceStatus | null;
      this.status.set(STATUSES.includes(status as InvoiceStatus) ? status : null);
      this.term = params.get('q') ?? '';
      this.reload();
    });
  }

  setStatus(status: InvoiceStatus | null): void {
    void this.router.navigate([], {
      queryParams: { status, q: this.term || null },
      queryParamsHandling: 'merge',
    });
  }

  applySearch(): void {
    void this.router.navigate([], {
      queryParams: { q: this.term || null, status: this.status() },
    });
  }

  label(invoice: Invoice): string {
    return STATUS_LABELS[invoice.status];
  }

  labelOf(status: InvoiceStatus): string {
    return STATUS_LABELS[status];
  }

  summary(): string {
    const total = this.invoices().length;
    const late = this.invoices().filter((i) => i.late).length;
    if (total === 0) return 'Aucun résultat';
    return late > 0 ? `${total} facture(s) · ${late} en retard` : `${total} facture(s)`;
  }

  private reload(): void {
    this.loading.set(true);
    this.api.list({ status: this.status() ?? undefined, q: this.term }).subscribe({
      next: (invoices) => {
        this.invoices.set(invoices);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }
}
