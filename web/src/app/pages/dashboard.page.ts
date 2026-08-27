import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { DashboardApi } from '../core/api.service';
import { formatCents, formatDateShort } from '../core/money';
import type { DashboardSummary, MonthlyRevenue } from '../core/models';

@Component({
  selector: 'app-dashboard',
  imports: [RouterLink],
  template: `
    <header class="page-head">
      <div>
        <h1>Tableau de bord</h1>
        <p class="lead">Vue d'ensemble de votre facturation.</p>
      </div>
      <a class="btn btn-primary" routerLink="/invoices/new">Nouvelle facture</a>
    </header>

    @if (loading()) {
      <div class="kpis">
        @for (i of [1, 2, 3, 4]; track i) {
          <div class="card kpi"><span class="skeleton" style="height:3.5rem"></span></div>
        }
      </div>
    } @else if (data(); as d) {
      <section class="kpis">
        <div class="card kpi">
          <p class="label">Facturé</p>
          <p class="value" data-testid="kpi-invoiced">{{ money(d.invoicedCents) }}</p>
          <p class="sub">hors brouillons et annulations</p>
        </div>
        <div class="card kpi">
          <p class="label">Encaissé</p>
          <p class="value">{{ money(d.paidCents) }}</p>
          <p class="sub">{{ collectionRate() }} du facturé</p>
        </div>
        <div class="card kpi">
          <p class="label">En attente</p>
          <p class="value">{{ money(d.outstandingCents) }}</p>
          <p class="sub">{{ d.countByStatus.SENT }} facture(s) envoyée(s)</p>
        </div>
        <div class="card kpi" [class.alert]="d.overdueCount > 0">
          <p class="label">En retard</p>
          <p class="value" data-testid="kpi-overdue">{{ money(d.overdueCents) }}</p>
          <p class="sub">{{ d.overdueCount }} facture(s) échue(s)</p>
        </div>
      </section>

      @if (d.overdueInvoices.length > 0) {
        <section class="card overdue" data-testid="overdue-panel">
          <h2>À relancer</h2>
          <ul>
            @for (inv of d.overdueInvoices; track inv.id) {
              <li>
                <a [routerLink]="['/invoices', inv.id]">
                  <span class="who">
                    <code>{{ inv.number }}</code>
                    <span>{{ inv.clientName }}</span>
                  </span>
                  <span class="when">
                    échue le {{ date(inv.dueDate) }}
                    <span class="badge late">{{ inv.daysLate }} j</span>
                  </span>
                  <span class="amount">{{ money(inv.amountCents) }}</span>
                </a>
              </li>
            }
          </ul>
        </section>
      }

      <section class="card chart">
        <h2>Six derniers mois</h2>
        @if (maxMonth() === 0) {
          <p class="empty" style="border:none;padding:2rem 0">Aucune facture émise sur la période.</p>
        } @else {
          <div class="bars">
            @for (m of d.monthlyRevenue; track m.month) {
              <div class="bar-group">
                <div class="stack" [title]="tooltip(m)">
                  <!-- Deux barres superposées : l'encaissé est un sous-ensemble du
                       facturé, les empiler additionnerait deux fois les mêmes euros. -->
                  <span class="bar invoiced" [style.height.%]="height(m.invoicedCents)"></span>
                  <span class="bar paid" [style.height.%]="height(m.paidCents)"></span>
                </div>
                <span class="month">{{ monthLabel(m.month) }}</span>
              </div>
            }
          </div>
          <div class="legend">
            <span><i class="sw invoiced"></i> Facturé</span>
            <span><i class="sw paid"></i> Encaissé</span>
          </div>
        }
      </section>
    }
  `,
  styles: `
    .overdue { padding: 1.25rem; margin-top: 1.25rem; }
    .overdue h2, .chart h2 { font-size: 0.8rem; text-transform: uppercase; letter-spacing: 0.05em; color: var(--content-subtle); margin-bottom: 0.9rem; }
    .overdue ul { list-style: none; margin: 0; padding: 0; display: grid; gap: 0.15rem; }
    .overdue a {
      display: grid; grid-template-columns: 1fr auto auto; gap: 1rem; align-items: center;
      padding: 0.6rem 0.5rem; border-radius: var(--radius);
      text-decoration: none; color: var(--content); font-size: 0.875rem;
    }
    .overdue a:hover { background: var(--surface-hover); }
    .who { display: flex; gap: 0.6rem; align-items: baseline; min-width: 0; }
    .who code { font-size: 0.75rem; color: var(--content-subtle); }
    .who span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .when { color: var(--content-muted); font-size: 0.8125rem; white-space: nowrap; }
    .amount { font-variant-numeric: tabular-nums; font-weight: 500; white-space: nowrap; }

    .chart { padding: 1.25rem; margin-top: 1.25rem; }
    .bars { display: grid; grid-auto-flow: column; grid-auto-columns: 1fr; gap: 0.75rem; height: 10rem; align-items: end; }
    .bar-group { display: grid; gap: 0.5rem; justify-items: center; height: 100%; grid-template-rows: 1fr auto; }
    .stack { position: relative; width: 100%; max-width: 3rem; height: 100%; display: flex; align-items: flex-end; }
    .bar { position: absolute; bottom: 0; width: 100%; border-radius: 0.25rem 0.25rem 0 0; min-height: 2px; }
    .bar.invoiced { background: var(--accent-soft); }
    .bar.paid { background: var(--accent); }
    .month { font-size: 0.7rem; color: var(--content-subtle); }
    .legend { display: flex; gap: 1rem; margin-top: 0.9rem; font-size: 0.75rem; color: var(--content-muted); }
    .sw { display: inline-block; width: 0.6rem; height: 0.6rem; border-radius: 2px; margin-right: 0.3rem; }
    .sw.invoiced { background: var(--accent-soft); }
    .sw.paid { background: var(--accent); }

    @media (max-width: 640px) { .overdue a { grid-template-columns: 1fr; gap: 0.25rem; } }
  `,
})
export class DashboardPage {
  private readonly api = inject(DashboardApi);

  readonly data = signal<DashboardSummary | null>(null);
  readonly loading = signal(true);

  readonly money = formatCents;
  readonly date = formatDateShort;

  /** Hauteur de référence des barres : le mois le plus fort de la période. */
  readonly maxMonth = computed(() =>
    Math.max(0, ...(this.data()?.monthlyRevenue ?? []).map((m) => m.invoicedCents)),
  );

  constructor() {
    this.api.summary().subscribe({
      next: (summary) => {
        this.data.set(summary);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  collectionRate(): string {
    const d = this.data();
    if (!d || d.invoicedCents === 0) return '—';
    return `${Math.round((d.paidCents / d.invoicedCents) * 100)} %`;
  }

  height(cents: number): number {
    const max = this.maxMonth();
    return max === 0 ? 0 : (cents / max) * 100;
  }

  monthLabel(month: string): string {
    const [year, m] = month.split('-');
    return new Date(Number(year), Number(m) - 1, 1)
      .toLocaleDateString('fr-FR', { month: 'short' })
      .replace('.', '');
  }

  tooltip(m: MonthlyRevenue): string {
    return `${this.monthLabel(m.month)} — facturé ${formatCents(m.invoicedCents)}, encaissé ${formatCents(m.paidCents)}`;
  }
}
