import { Injectable, computed, inject, signal } from '@angular/core';
import { AuthService } from '@auth0/auth0-angular';
import { Observable, of } from 'rxjs';
import {
  catchError,
  distinctUntilChanged,
  finalize,
  map,
  shareReplay,
  switchMap,
  tap,
} from 'rxjs/operators';
import { environment } from '../../../environments/environment';

interface JwtPayload {
  permissions?: string[];
}

@Injectable({
  providedIn: 'root',
})
export class PermissionService {
  private auth = inject(AuthService);

  private permissionsSignal = signal<string[]>([]);
  private hasLoaded = false;
  private inFlight$: Observable<string[]> | null = null;

  readonly permissions = this.permissionsSignal.asReadonly();
  readonly canCreateFood = computed(() => this.hasPermission('create:foods'));
  readonly canUpdateFood = computed(() => this.hasPermission('update:foods'));
  readonly canDeleteFood = computed(() => this.hasPermission('delete:foods'));
  readonly canManageFoods = computed(
    () => this.canCreateFood() || this.canUpdateFood() || this.canDeleteFood()
  );

  constructor() {
    this.auth.isAuthenticated$
      .pipe(
        distinctUntilChanged(),
        switchMap((isAuthenticated) => {
          if (!isAuthenticated) {
            this.hasLoaded = false;
            this.permissionsSignal.set([]);
            return of([]);
          }
          return this.ensurePermissionsLoaded$(true);
        })
      )
      .subscribe();
  }

  hasPermission(permission: string): boolean {
    return this.permissionsSignal().includes(permission);
  }

  ensurePermissionsLoaded$(forceRefresh = false): Observable<string[]> {
    if (this.hasLoaded && !forceRefresh) {
      return of(this.permissionsSignal());
    }

    if (this.inFlight$) {
      return this.inFlight$;
    }

    this.inFlight$ = this.auth
      .getAccessTokenSilently({
        authorizationParams: {
          audience: environment.auth0.audience,
        },
      })
      .pipe(
        map((token) => this.extractPermissions(token)),
        catchError(() => of([])),
        tap((perms) => {
          this.permissionsSignal.set(perms);
          this.hasLoaded = true;
        }),
        finalize(() => {
          this.inFlight$ = null;
        }),
        shareReplay(1)
      );

    return this.inFlight$;
  }

  private extractPermissions(token: string | undefined): string[] {
    if (!token) {
      return [];
    }

    try {
      const parts = token.split('.');
      const payloadPart = parts[1];
      if (parts.length !== 3 || !payloadPart) {
        return [];
      }

      const base64 = payloadPart.replace(/-/g, '+').replace(/_/g, '/');
      const padded = base64.padEnd(
        base64.length + ((4 - (base64.length % 4)) % 4),
        '='
      );
      const decoded = JSON.parse(atob(padded)) as JwtPayload;

      return Array.isArray(decoded.permissions) ? decoded.permissions : [];
    } catch {
      return [];
    }
  }
}