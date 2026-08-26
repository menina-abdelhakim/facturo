import { HttpErrorResponse, type HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';

/**
 * Ajoute le jeton à chaque appel, et déconnecte sur un 401.
 *
 * <p>Un 403 n'est volontairement pas traité comme une déconnexion : le jeton est
 * valable, c'est le rôle qui ne suffit pas. Déconnecter l'utilisateur dans ce cas
 * serait déroutant.
 */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);
  const token = auth.token();

  const authorised =
    token && request.url.startsWith('/api') && !request.url.includes('/auth/login')
      ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
      : request;

  return next(authorised).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401 && auth.isAuthenticated()) {
        auth.logout();
      }
      return throwError(() => error);
    }),
  );
};
