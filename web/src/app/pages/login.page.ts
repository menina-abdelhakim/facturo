import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../core/auth.service';

@Component({
  selector: 'app-login',
  imports: [FormsModule],
  template: `
    <main class="login">
      <form class="card panel" (ngSubmit)="submit()">
        <div class="brand">
          <span class="mark">F</span>
          <span>Facturo</span>
        </div>
        <h1>Connexion</h1>
        <p class="lead">Accédez à vos clients et à vos factures.</p>

        <label class="field">
          <span>Email</span>
          <input class="input" type="email" name="email" autocomplete="email"
                 [(ngModel)]="email" required />
        </label>

        <label class="field">
          <span>Mot de passe</span>
          <input class="input" type="password" name="password" autocomplete="current-password"
                 [(ngModel)]="password" required />
        </label>

        @if (error()) {
          <p class="alert" role="alert" data-testid="login-error">{{ error() }}</p>
        }

        <button class="btn btn-primary block" type="submit" [disabled]="pending()">
          {{ pending() ? 'Connexion…' : 'Se connecter' }}
        </button>

        <div class="demo">
          <p class="demo-title">Comptes de démonstration</p>
          <p><code>admin@facturo.dev</code> — administrateur</p>
          <p><code>user@facturo.dev</code> — utilisateur</p>
          <p class="demo-pwd">Mot de passe : <code>demo1234</code></p>
        </div>
      </form>
    </main>
  `,
  styles: `
    .login { min-height: 100vh; display: grid; place-items: center; padding: 1.5rem; }
    .panel { width: 100%; max-width: 24rem; padding: 2rem; }
    .brand { display: flex; align-items: center; gap: 0.55rem; font-weight: 600; margin-bottom: 1.5rem; }
    .mark {
      display: grid; place-items: center; width: 1.75rem; height: 1.75rem;
      border-radius: 0.5rem; background: var(--accent); color: var(--content-inverse);
      font-size: 0.9rem; font-weight: 700;
    }
    h1 { font-size: 1.4rem; }
    .lead { color: var(--content-muted); font-size: 0.875rem; margin: 0.35rem 0 1.5rem; }
    .block { width: 100%; }
    .demo {
      margin-top: 1.75rem; padding: 0.9rem; border-radius: var(--radius);
      background: var(--surface-muted); font-size: 0.8125rem; color: var(--content-muted);
    }
    .demo-title { font-size: 0.7rem; text-transform: uppercase; letter-spacing: 0.05em; margin-bottom: 0.5rem; }
    .demo p { line-height: 1.6; }
    .demo-pwd { margin-top: 0.4rem; }
    code { color: var(--content); }
  `,
})
export class LoginPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  email = 'admin@facturo.dev';
  password = 'demo1234';

  readonly pending = signal(false);
  readonly error = signal<string | null>(null);

  submit(): void {
    this.pending.set(true);
    this.error.set(null);

    this.auth.login(this.email, this.password).subscribe({
      next: () => {
        // Par défaut le tableau de bord : c'est la vue qui répond à « où j'en suis ».
        const redirect = this.route.snapshot.queryParamMap.get('redirect') ?? '/';
        void this.router.navigateByUrl(redirect);
      },
      error: () => {
        // Message unique : le serveur ne distingue pas non plus les deux cas.
        this.error.set('Email ou mot de passe incorrect.');
        this.pending.set(false);
      },
    });
  }
}
