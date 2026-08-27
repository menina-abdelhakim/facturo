import { Component, inject, input, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { InvoiceApi } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { formatCents, formatDate, formatVatRate } from '../core/money';
import { ToastService } from '../shared/toast.service';
import { STATUS_LABELS, STATUS_TRANSITIONS, type Invoice, type InvoiceStatus } from '../core/models';

@Component({
  selector: 'app-invoice-detail',
  imports: [RouterLink],
  template: `
    <a class="back" routerLink="/invoices">← Retour aux factures</a>

    @if (error()) { <p class="alert" role="alert" data-testid="detail-error">{{ error() }}</p> }

    @if (invoice(); as inv) {
      <header class="head">
        <div>
          <div class="tags">
            <code>{{ inv.number }}</code>
            <span class="badge" data-testid="status-badge" [class]="'st-' + inv.status">
              {{ statusLabel(inv.status) }}
            </span>
            @if (inv.late) { <span class="badge late">En retard</span> }
          </div>
          <h1>{{ inv.clientName }}</h1>
          <p class="lead">Émise le {{ date(inv.issueDate) }} · échéance le {{ date(inv.dueDate) }}</p>
        </div>
      </header>

      <div class="cols">
        <div class="card">
          <table>
            <thead>
              <tr><th>Description</th><th class="num">Qté</th><th class="num">P.U. HT</th><th class="num">TVA</th><th class="num">Total HT</th></tr>
            </thead>
            <tbody>
              @for (line of inv.lines ?? []; track line.id) {
                <tr>
                  <td>{{ line.description }}</td>
                  <td class="num">{{ line.quantity }}</td>
                  <td class="num">{{ money(line.unitPriceCents) }}</td>
                  <td class="num">{{ vatLabel(line.vatRateBp) }}</td>
                  <td class="num">{{ money(line.amountExclVatCents) }}</td>
                </tr>
              }
            </tbody>
          </table>

          <div class="totals">
            @for (rate of vatEntries(inv); track rate.key) {
              <div class="row muted">
                <span>dont TVA {{ vatLabel(+rate.key) }}</span><span>{{ money(rate.value) }}</span>
              </div>
            }
            <div class="row"><span>Total HT</span><span>{{ money(inv.totalExclVatCents) }}</span></div>
            <div class="row"><span>Total TVA</span><span>{{ money(inv.totalVatCents) }}</span></div>
            <div class="row strong">
              <span>Total TTC</span>
              <span data-testid="total-incl">{{ money(inv.totalInclVatCents) }}</span>
            </div>
          </div>
        </div>

        <aside class="card side">
          <h2>Actions</h2>
          @if (transitions(inv).length === 0) {
            <p class="muted-text">Cette facture est finalisée : aucune action possible.</p>
          } @else {
            <div class="buttons">
              @for (target of transitions(inv); track target) {
                <button class="btn btn-sm" type="button"
                        [attr.data-testid]="'to-' + target"
                        [disabled]="working()"
                        (click)="move(inv, target)">
                  Marquer « {{ statusLabel(target) }} »
                </button>
              }
            </div>
          }

          @if (inv.status === 'DRAFT') {
            <a class="btn btn-sm edit" [routerLink]="['/invoices', inv.id, 'edit']" data-testid="edit-invoice">
              Modifier
            </a>
          }

          <button class="btn btn-sm dup" type="button" data-testid="duplicate-invoice"
                  [disabled]="working()" (click)="duplicate(inv)">
            Dupliquer
          </button>

          <button class="btn btn-sm pdf" type="button" data-testid="download-pdf"
                  [disabled]="downloading()" (click)="download(inv)">
            {{ downloading() ? 'Génération…' : 'Télécharger le PDF' }}
          </button>

          @if (inv.status === 'DRAFT' && auth.isAdmin()) {
            <button class="btn btn-sm btn-danger delete" type="button" (click)="remove(inv)">
              Supprimer le brouillon
            </button>
          }
        </aside>
      </div>
    } @else if (!error()) {
      <p class="empty">Chargement…</p>
    }
  `,
  styles: `
    .back { display: inline-block; margin-bottom: 1rem; color: var(--content-muted); text-decoration: none; font-size: 0.875rem; }
    .back:hover { color: var(--content); }
    .head { margin-bottom: 1.5rem; }
    .tags { display: flex; align-items: center; gap: 0.5rem; margin-bottom: 0.5rem; }
    h1 { font-size: 1.5rem; }
    h2 { font-size: 0.8rem; text-transform: uppercase; letter-spacing: 0.05em; color: var(--content-subtle); margin-bottom: 0.85rem; }
    .lead { color: var(--content-muted); font-size: 0.875rem; margin-top: 0.35rem; }
    .cols { display: grid; grid-template-columns: minmax(0,1fr) 17rem; gap: 1.25rem; align-items: start; }
    .side { padding: 1.15rem; }
    .buttons { display: grid; gap: 0.5rem; }
    .edit, .dup { width: 100%; margin-top: 0.5rem; }
    .pdf { width: 100%; margin-top: 0.5rem; }
    .delete { width: 100%; margin-top: 0.5rem; }
    .totals { padding: 1rem 1rem 1.15rem; display: grid; gap: 0.4rem; }
    .row { display: flex; justify-content: space-between; font-size: 0.875rem; font-variant-numeric: tabular-nums; }
    .row.muted { color: var(--content-muted); font-size: 0.8125rem; }
    .row.strong { font-weight: 600; font-size: 1rem; padding-top: 0.5rem; border-top: 1px solid var(--border); }
    .muted-text { color: var(--content-muted); font-size: 0.8125rem; }
    code { font-size: 0.8125rem; color: var(--content-muted); }
    .st-DRAFT { background: var(--surface-muted); color: var(--content-muted); }
    .st-SENT { background: var(--accent-soft); color: var(--accent); }
    .st-PAID { background: var(--success-soft); color: var(--success); }
    .st-CANCELLED { background: var(--surface-muted); color: var(--content-subtle); }
    .late { background: var(--danger-soft); color: var(--danger); }
    .alert { margin-bottom: 1rem; }
    @media (max-width: 900px) { .cols { grid-template-columns: 1fr; } }
  `,
})
export class InvoiceDetailPage {
  private readonly api = inject(InvoiceApi);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  readonly auth = inject(AuthService);
  private readonly toasts = inject(ToastService);

  /** Lié depuis la route grâce à withComponentInputBinding(). */
  readonly id = input.required<string>();

  readonly invoice = signal<Invoice | null>(null);
  readonly error = signal<string | null>(null);
  readonly working = signal(false);
  readonly downloading = signal(false);

  readonly money = formatCents;
  readonly vatLabel = formatVatRate;
  readonly date = formatDate;

  constructor() {
    /*
     * S'abonner au paramètre plutôt que de charger dans ngOnInit : quand on
     * passe d'une facture à une autre, Angular réutilise le composant et
     * ngOnInit ne se rejoue pas. L'écran resterait sur la facture précédente —
     * ce que fait précisément la duplication, qui redirige vers la copie.
     */
    this.route.paramMap.subscribe((params) => {
      const id = Number(params.get('id'));
      if (Number.isFinite(id)) this.load(id);
    });
  }

  statusLabel(status: InvoiceStatus): string {
    return STATUS_LABELS[status];
  }

  /**
   * Les transitions viennent de la même table que celle du serveur : l'interface
   * ne propose donc que des actions qui seront acceptées.
   */
  transitions(invoice: Invoice): InvoiceStatus[] {
    return STATUS_TRANSITIONS[invoice.status];
  }

  vatEntries(invoice: Invoice): { key: string; value: number }[] {
    return Object.entries(invoice.vatByRate ?? {}).map(([key, value]) => ({ key, value }));
  }

  /** Refacturer les mêmes conditions est le geste le plus courant. */
  duplicate(invoice: Invoice): void {
    this.working.set(true);
    this.api.duplicate(invoice.id).subscribe({
      next: (copy) => {
        this.working.set(false);
        this.toasts.success(`Brouillon ${copy.number} créé.`);
        void this.router.navigate(['/invoices', copy.id]);
      },
      error: (err) => {
        this.working.set(false);
        this.toasts.error(this.readError(err, 'Duplication impossible.'));
      },
    });
  }

  download(invoice: Invoice): void {
    this.downloading.set(true);
    this.error.set(null);

    this.api.downloadPdf(invoice.id).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `${invoice.number}.pdf`;
        link.style.display = 'none';
        document.body.appendChild(link);
        link.click();

        // Révoquer dans la foulée annulerait le téléchargement : le navigateur
        // n'a pas encore commencé à lire le blob quand click() rend la main.
        // On libère au tour de boucle suivant, une fois la lecture engagée.
        setTimeout(() => {
          URL.revokeObjectURL(url);
          link.remove();
        }, 0);

        this.downloading.set(false);
      },
      error: () => {
        this.downloading.set(false);
        this.error.set('Le PDF n’a pas pu être généré.');
      },
    });
  }

  move(invoice: Invoice, target: InvoiceStatus): void {
    this.working.set(true);
    this.error.set(null);

    this.api.changeStatus(invoice.id, target).subscribe({
      next: (updated) => {
        this.invoice.set(updated);
        this.working.set(false);
        this.toasts.success(`Facture marquée « ${STATUS_LABELS[target]} ».`);
      },
      error: (err) => {
        this.working.set(false);
        this.error.set(this.readError(err, 'Changement de statut refusé.'));
      },
    });
  }

  remove(invoice: Invoice): void {
    this.api.remove(invoice.id).subscribe({
      next: () => void this.router.navigate(['/invoices']),
      error: (err) => this.error.set(this.readError(err, 'Suppression impossible.')),
    });
  }

  private load(id: number): void {
    this.error.set(null);
    this.api.get(id).subscribe({
      next: (invoice) => this.invoice.set(invoice),
      error: () => this.error.set('Facture introuvable.'),
    });
  }

  private readError(err: unknown, fallback: string): string {
    const problem = (err as { error?: { detail?: string } })?.error;
    return problem?.detail ?? fallback;
  }
}
