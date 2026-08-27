import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { ToastsComponent } from '../shared/toasts.component';

@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, ToastsComponent],
  template: `
    <div class="layout">
      <aside>
        <a class="brand" routerLink="/invoices">
          <span class="mark">F</span>
          <span>Facturo</span>
        </a>

        <nav>
          <a routerLink="/" routerLinkActive="active" [routerLinkActiveOptions]="{ exact: true }">
            Tableau de bord
          </a>
          <a routerLink="/invoices" routerLinkActive="active">Factures</a>
          <a routerLink="/clients" routerLinkActive="active">Clients</a>
        </nav>

        <div class="user">
          <div class="who">
            <span class="name">{{ auth.user()?.fullName }}</span>
            <span class="role">{{ auth.isAdmin() ? 'Administrateur' : 'Utilisateur' }}</span>
          </div>
          <button class="btn btn-sm" type="button" (click)="auth.logout()">Déconnexion</button>
        </div>
      </aside>

      <main><router-outlet /></main>
    </div>

    <!--
      Hors de .layout : à l'intérieur, l'hôte du composant devient un troisième
      élément de la grille et ouvre une deuxième ligne, ce qui empêche la barre
      latérale de s'étendre sur toute la hauteur.
    -->
    <app-toasts />
  `,
  styles: `
    .layout { display: grid; grid-template-columns: 15rem 1fr; min-height: 100vh; }
    aside {
      display: flex; flex-direction: column; gap: 1.5rem;
      padding: 1rem; background: var(--surface); border-right: 1px solid var(--border);
    }
    .brand {
      display: flex; align-items: center; gap: 0.55rem;
      font-weight: 600; color: var(--content); text-decoration: none; padding: 0.35rem;
    }
    .mark {
      display: grid; place-items: center; width: 1.75rem; height: 1.75rem;
      border-radius: 0.5rem; background: var(--accent); color: var(--content-inverse);
      font-size: 0.9rem; font-weight: 700;
    }
    nav { display: flex; flex-direction: column; gap: 0.15rem; flex: 1; }
    nav a {
      padding: 0.55rem 0.75rem; border-radius: var(--radius);
      color: var(--content-muted); text-decoration: none;
      font-size: 0.875rem; font-weight: 500;
    }
    nav a:hover { background: var(--surface-hover); color: var(--content); }
    nav a.active { background: var(--accent-soft); color: var(--accent); }
    .user { border-top: 1px solid var(--border); padding-top: 1rem; display: grid; gap: 0.6rem; }
    .who { display: grid; line-height: 1.3; }
    .name { font-size: 0.875rem; font-weight: 500; }
    .role { font-size: 0.75rem; color: var(--content-subtle); }
    main { padding: 2rem; max-width: 72rem; width: 100%; }

    @media (max-width: 800px) {
      .layout { grid-template-columns: 1fr; }
      aside { flex-direction: row; align-items: center; border-right: none; border-bottom: 1px solid var(--border); }
      nav { flex-direction: row; }
      main { padding: 1.25rem; }
    }
  `,
})
export class ShellPage {
  readonly auth = inject(AuthService);
}
