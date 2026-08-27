import { Component, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { ClientApi, InvoiceApi } from '../core/api.service';
import { formatCents, formatVatRate, parseEurosToCents } from '../core/money';
import { VAT_RATES, type Client, type InvoiceLineRequest } from '../core/models';
import { previewTotals } from '../core/totals';
import { ToastService } from '../shared/toast.service';

interface DraftLine {
  description: string;
  quantity: number;
  /** Saisi en euros, converti en centimes à l'envoi. */
  unitPrice: string;
  vatRateBp: number;
}

const today = () => new Date().toISOString().slice(0, 10);
const inDays = (days: number) =>
  new Date(Date.now() + days * 86_400_000).toISOString().slice(0, 10);

@Component({
  selector: 'app-invoice-new',
  imports: [FormsModule, RouterLink],
  template: `
    <header class="head">
      <div>
        <h1>{{ editing() ? 'Modifier la facture' : 'Nouvelle facture' }}</h1>
        <p class="lead">
          @if (editing()) { Le numéro et la séquence restent inchangés. }
          @else { Le numéro est attribué automatiquement à l'enregistrement. }
        </p>
      </div>
      <a class="btn" routerLink="/invoices">Annuler</a>
    </header>

    @if (error()) { <p class="alert" role="alert" data-testid="invoice-error">{{ error() }}</p> }

    <form class="card form" (ngSubmit)="submit()">
      <div class="grid3">
        <label class="field">
          <span>Client <em>*</em></span>
          <select class="input" name="clientId" required [(ngModel)]="clientId">
            <option [ngValue]="null" disabled>Choisir un client…</option>
            @for (client of clients(); track client.id) {
              <option [ngValue]="client.id">{{ client.name }}</option>
            }
          </select>
          @if (clients().length === 0) {
            <span class="hint">Aucun client : créez-en un d'abord.</span>
          }
        </label>

        <label class="field">
          <span>Date d'émission</span>
          <input class="input" type="date" name="issueDate" [(ngModel)]="issueDate" />
        </label>

        <label class="field">
          <span>Échéance</span>
          <input class="input" type="date" name="dueDate" [(ngModel)]="dueDate" />
        </label>
      </div>

      <h2>Lignes</h2>
      <div class="lines">
        <div class="line head-row">
          <span>Description</span><span>Quantité</span><span>Prix unitaire HT</span><span>TVA</span><span></span>
        </div>

        @for (line of lines(); track $index) {
          <!--
            NgModel déclare une entrée « name » : une liaison [name] lui est
            destinée et n'atteint jamais l'attribut HTML. Les tests s'appuient
            donc sur data-testid, dont l'intention est de toute façon plus claire.
          -->
          <div class="line">
            <input class="input" [name]="'d' + $index" [attr.data-testid]="'line-description-' + $index"
                   placeholder="Prestation" [(ngModel)]="line.description" />
            <input class="input" type="number" step="0.001" min="0.001" [name]="'q' + $index"
                   [attr.data-testid]="'line-quantity-' + $index" [(ngModel)]="line.quantity" />
            <input class="input" [name]="'p' + $index" [attr.data-testid]="'line-price-' + $index"
                   placeholder="0,00" [(ngModel)]="line.unitPrice" />
            <select class="input" [name]="'v' + $index" [attr.data-testid]="'line-vat-' + $index"
                    [(ngModel)]="line.vatRateBp">
              @for (rate of vatRates; track rate.bp) {
                <option [ngValue]="rate.bp">{{ rate.label }}</option>
              }
            </select>
            <button class="btn btn-sm btn-danger" type="button"
                    [disabled]="lines().length === 1" (click)="removeLine($index)">✕</button>
          </div>
        }
      </div>

      <button class="btn btn-sm" type="button" (click)="addLine()">Ajouter une ligne</button>

      <div class="totals">
        @for (entry of preview().byRate; track entry.rateBp) {
          <div class="row muted">
            <span>TVA {{ vatLabel(entry.rateBp) }} sur {{ money(entry.base) }}</span>
            <span>{{ money(entry.vat) }}</span>
          </div>
        }
        <div class="row"><span>Total HT</span><span>{{ money(preview().exclVat) }}</span></div>
        <div class="row"><span>Total TVA</span><span>{{ money(preview().vat) }}</span></div>
        <div class="row strong"><span>Total TTC</span><span data-testid="preview-total">{{ money(preview().inclVat) }}</span></div>
      </div>

      <div class="actions">
        <button class="btn btn-primary" type="submit" [disabled]="saving() || !clientId">
          {{ saving() ? 'Enregistrement…' : editing() ? 'Enregistrer' : 'Créer la facture' }}
        </button>
      </div>
    </form>
  `,
  styles: `
    .head { display: flex; justify-content: space-between; align-items: flex-start; gap: 1rem; margin-bottom: 1.5rem; }
    h1 { font-size: 1.5rem; }
    h2 { font-size: 0.95rem; margin: 1.25rem 0 0.75rem; }
    .lead { color: var(--content-muted); font-size: 0.875rem; margin-top: 0.25rem; }
    .form { padding: 1.5rem; }
    .grid3 { display: grid; grid-template-columns: 2fr 1fr 1fr; gap: 0 1rem; }
    .lines { display: grid; gap: 0.5rem; }
    .line { display: grid; grid-template-columns: 3fr 1fr 1.2fr 2fr auto; gap: 0.5rem; align-items: center; }
    .head-row { font-size: 0.75rem; text-transform: uppercase; letter-spacing: 0.05em; color: var(--content-subtle); }
    .totals { margin-top: 1.5rem; padding-top: 1rem; border-top: 1px solid var(--border); display: grid; gap: 0.4rem; }
    .row { display: flex; justify-content: space-between; font-size: 0.875rem; font-variant-numeric: tabular-nums; }
    .row.muted { color: var(--content-muted); font-size: 0.8125rem; }
    .row.strong { font-weight: 600; font-size: 1rem; padding-top: 0.4rem; border-top: 1px solid var(--border); }
    .actions { margin-top: 1.5rem; }
    em { color: var(--danger); font-style: normal; }
    .alert { margin-bottom: 1rem; }
    @media (max-width: 900px) {
      .grid3, .line { grid-template-columns: 1fr; }
      .head-row { display: none; }
    }
  `,
})
export class InvoiceNewPage {
  private readonly clientApi = inject(ClientApi);
  private readonly invoiceApi = inject(InvoiceApi);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly toasts = inject(ToastService);

  /** Présent sur /invoices/:id/edit, absent sur /invoices/new. */
  readonly id = input<string>();
  readonly editing = signal(false);

  readonly clients = signal<Client[]>([]);
  readonly lines = signal<DraftLine[]>([this.emptyLine()]);
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);

  readonly vatRates = VAT_RATES;
  readonly money = formatCents;
  readonly vatLabel = formatVatRate;

  clientId: number | null = null;
  issueDate = today();
  dueDate = inDays(30);

  constructor() {
    this.clientApi.list().subscribe((clients) => {
      this.clients.set(clients);
      // Depuis la fiche d'un client, la facture le vise déjà.
      const preselected = this.route.snapshot.queryParamMap.get('clientId');
      if (preselected && !this.clientId) this.clientId = Number(preselected);
    });
  }

  ngOnInit(): void {
    const id = this.id();
    if (!id) return;

    this.editing.set(true);
    this.invoiceApi.get(Number(id)).subscribe({
      next: (invoice) => {
        this.clientId = invoice.clientId;
        this.issueDate = invoice.issueDate;
        this.dueDate = invoice.dueDate;
        this.lines.set(
          (invoice.lines ?? []).map((line) => ({
            description: line.description,
            quantity: Number(line.quantity),
            // Le formulaire saisit des euros ; la conversion est refaite à l'envoi.
            unitPrice: (line.unitPriceCents / 100).toFixed(2).replace('.', ','),
            vatRateBp: line.vatRateBp,
          })),
        );
      },
      error: () => this.toasts.error('Facture introuvable.'),
    });
  }

  preview() {
    return previewTotals(this.toRequestLines());
  }

  addLine(): void {
    this.lines.update((lines) => [...lines, this.emptyLine()]);
  }

  removeLine(index: number): void {
    this.lines.update((lines) => lines.filter((_, i) => i !== index));
  }

  submit(): void {
    if (!this.clientId) return;

    this.saving.set(true);
    this.error.set(null);

    const body = {
      clientId: this.clientId,
      issueDate: this.issueDate,
      dueDate: this.dueDate,
      lines: this.toRequestLines(),
    };
    const id = this.id();
    const request = id ? this.invoiceApi.update(Number(id), body) : this.invoiceApi.create(body);

    request.subscribe({
      next: (invoice) => {
        this.toasts.success(id ? 'Facture mise à jour.' : `Facture ${invoice.number} créée.`);
        void this.router.navigate(['/invoices', invoice.id]);
      },
      error: (err) => {
        this.saving.set(false);
        const problem = (err as { error?: { detail?: string } })?.error;
        this.error.set(problem?.detail ?? 'La facture n’a pas pu être enregistrée.');
      },
    });
  }

  private toRequestLines(): InvoiceLineRequest[] {
    return this.lines()
      .filter((line) => line.description.trim() !== '')
      .map((line) => ({
        description: line.description.trim(),
        quantity: Number(line.quantity) || 0,
        unitPriceCents: parseEurosToCents(line.unitPrice) ?? 0,
        vatRateBp: line.vatRateBp,
      }));
  }

  private emptyLine(): DraftLine {
    return { description: '', quantity: 1, unitPrice: '', vatRateBp: 2000 };
  }
}
