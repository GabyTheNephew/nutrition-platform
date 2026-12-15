import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { AuthService } from '@auth0/auth0-angular';
import { Observable, catchError, finalize, map, shareReplay, switchMap, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';

let inFlightRefresh$: Observable<string> | null = null;
let hasRefreshedRoleToken = false;

export const firstLoginRefreshInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);

  if (!req.url.startsWith(environment.apiBaseUrl)) {
    return next(req);
  }

  return next(req).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse) || error.status !== 403) {
        return throwError(() => error);
      }

      if (hasRefreshedRoleToken && !inFlightRefresh$) {
        return throwError(() => error);
      }

      if (!inFlightRefresh$) {
        hasRefreshedRoleToken = true;
        inFlightRefresh$ = auth.getAccessTokenSilently({ cacheMode: 'off' }).pipe(
          map((token) => {
            if (!token) {
              throw new Error('Empty access token returned on silent refresh');
            }
            return token;
          }),
          shareReplay(1),
          finalize(() => {
            inFlightRefresh$ = null;
          })
        );
      }

      return inFlightRefresh$.pipe(
        switchMap((freshToken) => {
          const retryReq = req.clone({
            setHeaders: {
              Authorization: `Bearer ${freshToken}`,
            },
          });
          return next(retryReq);
        }),
        catchError(() => throwError(() => error))
      );
    })
  );
};