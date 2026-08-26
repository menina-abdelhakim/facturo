import { inject } from '@angular/core';
import { Router, type CanActivateFn } from '@angular/router';
import { AuthService } from './auth.service';

export const authGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);

  if (auth.isAuthenticated()) return true;

  // L'URL demandée est conservée pour y revenir après connexion.
  return router.createUrlTree(['/login'], { queryParams: { redirect: state.url } });
};
