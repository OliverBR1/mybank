import { DOCUMENT } from '@angular/common';
import { HttpClient, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, map, tap } from 'rxjs';

/** Handled by the gateway, so it needs a full page load instead of a router link. */
export const LOGIN_URL = '/oauth2/authorization/keycloak';

/** The session lives in the gateway. Without one the API answers 401, and the person goes to the public page. */
export const sessionInterceptor: HttpInterceptorFn = (request, next) => {
  const router = inject(Router);
  return next(request).pipe(
    tap({
      error: (error: unknown) => {
        if (error instanceof HttpErrorResponse && error.status === 401) {
          void router.navigate(['/'], { queryParams: { aviso: 'sessao' } });
        }
      },
    }),
  );
};

@Injectable({ providedIn: 'root' })
export class Session {
  private readonly http = inject(HttpClient);
  private readonly location = inject(DOCUMENT).location;

  /** Reloads the site, which forgets everything on the screen and receives a new CSRF token. */
  logout(): Observable<void> {
    return this.http.post('/logout', null).pipe(
      tap(() => this.location.assign('/')),
      map(() => undefined),
    );
  }
}
