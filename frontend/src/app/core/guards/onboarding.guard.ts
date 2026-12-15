import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';
import { UserProfileApiService } from '../../features/user-profile/services/user-profile-api.service';

export const onboardingGuardFn: CanActivateFn = () => {
  const profileApi = inject(UserProfileApiService);
  const router = inject(Router);

  return profileApi.hasActiveProfile().pipe(
    map((hasProfile) => (hasProfile ? true : router.createUrlTree(['/onboarding'])))
  );
};