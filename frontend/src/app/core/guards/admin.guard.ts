import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs/operators';
import { PermissionService } from '../services/permission.service';

export const adminGuardFn: CanActivateFn = () => {
  const permissionService = inject(PermissionService);
  const router = inject(Router);

  return permissionService.ensurePermissionsLoaded$().pipe(
    map(() =>
      permissionService.canManageFoods()
        ? true
        : router.createUrlTree(['/foods'])
    )
  );
};