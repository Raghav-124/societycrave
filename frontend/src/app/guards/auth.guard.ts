import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of, switchMap } from 'rxjs';
import { AuthService } from '../services/auth.service';
import { ApiService } from '../services/api.service';
import { AdminAuthService } from '../services/admin-auth.service';

// These guards steer navigation for usability. Protected APIs still verify JWTs, ownership,
// active memberships and administrator roles on the backend.
export const authGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (auth.currentUser()) return true;
  if (auth.initialized()) return router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });
  return auth.loadCurrentUser().pipe(
    map(() => true),
    catchError(() => of(router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } })))
  );
};

export const adminGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AdminAuthService);
  const router = inject(Router);
  const login = () => router.createUrlTree(['/admin/login'], { queryParams: { returnUrl: state.url } });
  const authorized = () => {
    const admin = auth.currentAdmin();
    if (!admin) return login();
    if (admin.mustChangePassword && state.url !== '/admin/password') return router.createUrlTree(['/admin/password']);
    return true;
  };
  if (auth.currentAdmin() || auth.initialized()) return authorized();
  return auth.loadCurrentAdmin().pipe(
    map(() => authorized()),
    catchError(() => of(login()))
  );
};

/** Allows temporary-password sessions only onto the mandatory password-rotation screen. */
export const adminPasswordGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AdminAuthService);
  const router = inject(Router);
  const allowed = () => !!auth.currentAdmin() || router.createUrlTree(['/admin/login'], { queryParams: { returnUrl: state.url } });
  if (auth.currentAdmin() || auth.initialized()) return allowed();
  return auth.loadCurrentAdmin().pipe(map(() => allowed()), catchError(() => of(router.createUrlTree(['/admin/login']))));
};

/** The account-management screen is restricted to the Identity-owned Super Admin role. */
export const superAdminGuard: CanActivateFn = () => {
  const auth = inject(AdminAuthService);
  const router = inject(Router);
  const allowed = () => auth.currentAdmin()?.role === 'ADMIN' ? true : router.createUrlTree(['/admin/dashboard']);
  if (auth.currentAdmin() || auth.initialized()) return allowed();
  return auth.loadCurrentAdmin().pipe(map(() => allowed()), catchError(() => of(router.createUrlTree(['/admin/login']))));
};

export const onboardingGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (auth.currentUser()?.onboardingStatus === 'ACTIVE_MEMBERSHIP') return router.createUrlTree(['/']);
  return true;
};

export const homeGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const redirect = () => {
    const user = auth.currentUser();
    if (!user) return true;
    return router.createUrlTree([user.onboardingStatus === 'ONBOARDING_REQUIRED' ? '/join' : '/dashboard']);
  };
  if (auth.currentUser()) return redirect();
  return auth.loadCurrentUser().pipe(
    map(() => redirect()),
    catchError(() => of(true))
  );
};

export const residentGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  const api = inject(ApiService);
  const router = inject(Router);
  const authenticated$ = auth.currentUser()
    ? of(true)
    : auth.loadCurrentUser().pipe(map(() => true), catchError(() => of(false)));
  return authenticated$.pipe(switchMap(authenticated => {
    if (!authenticated) return of(router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } }));
    return api.activeMemberships().pipe(
      map(memberships => memberships.some(m => m.status === 'ACTIVE') ? true : router.createUrlTree(['/join'])),
      catchError(() => of(router.createUrlTree(['/join'])))
    );
  }));
};

export const chefGuard: CanActivateFn = (_route, state) => {
  const api = inject(ApiService);
  const router = inject(Router);
  return api.chef().pipe(
    map(() => true),
    catchError(() => of(router.createUrlTree(['/chef'], { queryParams: { returnUrl: state.url } })))
  );
};
