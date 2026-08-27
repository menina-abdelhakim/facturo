import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ClientApi } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { SkeletonRowsComponent } from '../shared/skeleton.component';
import { ToastService } from '../shared/toast.service';
import type { Client, ClientRequest } from '../core/models';

const EMPTY: ClientRequest = {
  name: '', email: null, siret: null, addressLine: null, postalCode: null, city: null,
};

@Component({
  selector: 'app-client-list',
  imports: [FormsModule, RouterLink, SkeletonRowsComponent],
  template: `
    <header class="head">
      <div>
        <h1>Clients</h1>
        <p class="lead">{{ clients().length }} client(s) enregistré(s)</p>
      </div>
      <button class="btn btn-primary" type="button" (click)="openCreate()">Nouveau client</button>
    </header>

    @if (error()) { <p class="alert" role="alert" data-testid="client-error">{{ error() }}</p> }

    @if (editing()) {
      <form class="card form" (ngSubmit)="save()">
        <h2>{{ editingId() ? 'Modifier le client' : 'Nouveau client' }}</h2>

        <label class="field">
          <span>Nom <em>*</em></span>
          <input class="input" name="name" required [(ngModel)]="draft.name" />
        </label>

        <div class="grid">
          <label class="field">
            <span>Email</span>
            <input class="input" type="email" name="email" [(ngModel)]="draft.email" />
          </label>
          <label class="field">
            <span>SIRET</span>
            <input class="input" name="siret" maxlength="14" [(ngModel)]="draft.siret" />
            <span class="hint">14 chiffres, ou laissez vide.</span>
          </label>
        </div>

        <label class="field">
          <span>Adresse</span>
          <input class="input" name="addressLine" [(ngModel)]="draft.addressLine" />
        </label>

        <div class="grid">
          <label class="field">
            <span>Code postal</span>
            <input class="input" name="postalCode" [(ngModel)]="draft.postalCode" />
          </label>
          <label class="field">
            <span>Ville</span>
            <input class="input" name="city" [(ngModel)]="draft.city" />
          </label>
        </div>

        <div class="actions">
          <button class="btn btn-primary" type="submit" [disabled]="saving()">
            {{ saving() ? 'Enregistrement…' : 'Enregistrer' }}
          </button>
          <button class="btn" type="button" (click)="cancel()">Annuler</button>
        </div>
      </form>
    }

    @if (loading()) {
      <!-- Squelette plutôt qu'un tableau vide : un tableau sans ligne se lit
           comme « aucun client », alors que la réponse n'est pas encore arrivée. -->
      <div class="card"><app-skeleton-rows [count]="4" /></div>
    } @else if (clients().length === 0) {
      <p class="empty">Aucun client. Créez-en un pour pouvoir facturer.</p>
    } @else {
      <div class="card">
        <table data-testid="client-table">
          <thead>
            <tr><th>Nom</th><th>Email</th><th>Ville</th><th>SIRET</th><th></th></tr>
          </thead>
          <tbody>
            @for (client of clients(); track client.id) {
              <tr>
                <td><a [routerLink]="['/clients', client.id]" class="name">{{ client.name }}</a></td>
                <td>{{ client.email ?? '—' }}</td>
                <td>{{ client.city ?? '—' }}</td>
                <td><code>{{ client.siret ?? '—' }}</code></td>
                <td class="num">
                  <button class="btn btn-sm" type="button" (click)="openEdit(client)">Modifier</button>
                  @if (auth.isAdmin()) {
                    <button class="btn btn-sm btn-danger" type="button" (click)="remove(client)">Supprimer</button>
                  }
                </td>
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
    h2 { font-size: 1rem; margin-bottom: 1.25rem; }
    .lead { color: var(--content-muted); font-size: 0.875rem; margin-top: 0.25rem; }
    .form { padding: 1.5rem; margin-bottom: 1.5rem; }
    .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 1rem; }
    .actions { display: flex; gap: 0.6rem; padding-top: 0.5rem; border-top: 1px solid var(--border); margin-top: 0.5rem; padding-top: 1.25rem; }
    em { color: var(--danger); font-style: normal; }
    code { font-size: 0.8125rem; color: var(--content-muted); }
    .name { color: var(--accent); text-decoration: none; font-weight: 500; }
    .name:hover { text-decoration: underline; }
    td.num button + button { margin-left: 0.4rem; }
    .alert { margin-bottom: 1rem; }
    @media (max-width: 700px) { .grid { grid-template-columns: 1fr; } }
  `,
})
export class ClientListPage {
  private readonly api = inject(ClientApi);
  readonly auth = inject(AuthService);
  private readonly toasts = inject(ToastService);

  readonly clients = signal<Client[]>([]);
  readonly loading = signal(true);
  readonly editing = signal(false);
  readonly editingId = signal<number | null>(null);
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);

  draft: ClientRequest = { ...EMPTY };

  constructor() {
    this.reload();
  }

  openCreate(): void {
    this.draft = { ...EMPTY };
    this.editingId.set(null);
    this.editing.set(true);
  }

  openEdit(client: Client): void {
    const { id, ...rest } = client;
    this.draft = { ...rest };
    this.editingId.set(id);
    this.editing.set(true);
  }

  cancel(): void {
    this.editing.set(false);
    this.error.set(null);
  }

  save(): void {
    this.saving.set(true);
    this.error.set(null);

    const id = this.editingId();
    const request = id ? this.api.update(id, this.draft) : this.api.create(this.draft);

    request.subscribe({
      next: () => {
        this.saving.set(false);
        this.editing.set(false);
        this.toasts.success(id ? 'Client mis à jour.' : 'Client créé.');
        this.reload();
      },
      error: (err) => {
        this.saving.set(false);
        this.error.set(this.readError(err, 'Enregistrement impossible.'));
      },
    });
  }

  remove(client: Client): void {
    this.error.set(null);
    this.api.remove(client.id).subscribe({
      next: () => {
        this.toasts.success('Client supprimé.');
        this.reload();
      },
      // Le serveur refuse de supprimer un client facturé : on affiche sa raison.
      error: (err) => this.error.set(this.readError(err, 'Suppression impossible.')),
    });
  }

  private reload(): void {
    this.api.list().subscribe({
      next: (clients) => {
        this.clients.set(clients);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  /** L'API répond en RFC 7807 : le champ `detail` porte le message métier. */
  private readError(err: unknown, fallback: string): string {
    const problem = (err as { error?: { detail?: string } })?.error;
    return problem?.detail ?? fallback;
  }
}
