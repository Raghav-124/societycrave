import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, catchError, finalize, firstValueFrom, map, of, shareReplay, switchMap, tap, throwError } from 'rxjs';

export type UserRole = 'RESIDENT' | 'ADMIN' | 'MARKETPLACE_ADMIN';
export type AvatarPreference = 'AUTO' | 'INITIALS';

export interface CurrentUser {
  id: string;
  email: string;
  displayName: string | null;
  role?: UserRole;
  profilePhotoUrl?: string | null;
  customProfilePhotoUrl?: string | null;
  googleProfilePhotoUrl?: string | null;
  avatarPreference?: AvatarPreference;
  hasCustomProfilePhoto?: boolean;
  onboardingStatus: 'ONBOARDING_REQUIRED' | 'ACTIVE_MEMBERSHIP';
}

/** Holds the browser's view of the HttpOnly Identity session without copying tokens into JavaScript storage. */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  readonly currentUser = signal<CurrentUser | null>(null);
  /** Changes on every accepted session transition so late requests cannot restore a previous session's state. */
  readonly sessionVersion = signal(0);
  readonly loading = signal(true);
  readonly initialized = signal(false);
  private loadRequest$: Observable<CurrentUser> | null = null;
  private csrfInitialization$: Observable<void> | null = null;
  private logoutRequest$: Observable<void> | null = null;
  private localTestLogin$: Observable<CurrentUser> | null = null;

  initialize(): Promise<CurrentUser | null> {
    return firstValueFrom(this.loadCurrentUser().pipe(
      catchError(() => of(null)),
      // OAuth success invalidates the previous CSRF cookie. Finish this request before any page can mutate.
      switchMap(user => this.initializeCsrfToken().pipe(
        map(() => user),
        // Keep public routes available during an outage; logout fails closed if its fresh-token request fails.
        catchError(() => of(user))
      ))
    ));
  }

  loadCurrentUser(): Observable<CurrentUser> {
    if (this.loadRequest$) return this.loadRequest$;

    // Guards and the app initializer may ask at the same time; share one session request until it settles.
    this.loading.set(true);
    this.loadRequest$ = this.http.get<CurrentUser>('/api/auth/me', { withCredentials: true }).pipe(
      tap(user => this.publishSession(user)),
      catchError(error => {
        this.publishSession(null);
        return throwError(() => error);
      }),
      finalize(() => {
        this.loading.set(false);
        this.initialized.set(true);
        this.loadRequest$ = null;
      }),
      shareReplay({ bufferSize: 1, refCount: false })
    );
    return this.loadRequest$;
  }

  logout(): Observable<void> {
    if (this.logoutRequest$) return this.logoutRequest$;

    this.logoutRequest$ = this.initializeCsrfToken().pipe(
      switchMap(() => this.http.post<void>('/api/auth/logout', {}, { withCredentials: true })),
      tap(() => this.publishSession(null)),
      finalize(() => { this.logoutRequest$ = null; }),
      shareReplay({ bufferSize: 1, refCount: false })
    );
    return this.logoutRequest$;
  }

  private initializeCsrfToken(): Observable<void> {
    if (this.csrfInitialization$) return this.csrfInitialization$;

    // Coalesce overlapping startup/logout calls so they cannot issue competing first-time cookies.
    this.csrfInitialization$ = this.http.get<unknown>('/api/auth/csrf', { withCredentials: true }).pipe(
      map(() => undefined),
      finalize(() => { this.csrfInitialization$ = null; }),
      shareReplay({ bufferSize: 1, refCount: false })
    );
    return this.csrfInitialization$;
  }

  startGoogleSignIn(): void {
    window.location.assign('/oauth2/authorization/google');
  }

  /** Uses Identity's explicitly opted-in development endpoint and then reloads its real browser session. */
  loginAsLocalTestIdentity(identity: 'RESIDENT' | 'CHEF'): Observable<CurrentUser> {
    if (this.localTestLogin$) return this.localTestLogin$;
    this.publishSession(null);
    this.localTestLogin$ = this.initializeCsrfToken().pipe(
      switchMap(() => this.http.post<void>('/api/dev/test-auth/login', { identity }, { withCredentials: true })),
      switchMap(() => this.loadCurrentUser()),
      switchMap(user => this.initializeCsrfToken().pipe(map(() => user))),
      finalize(() => { this.localTestLogin$ = null; }),
      shareReplay({ bufferSize: 1, refCount: false })
    );
    return this.localTestLogin$;
  }

  /** Invalidates only the session that issued a failed authenticated request. */
  expireSession(userId: string, version: number): void {
    if (this.sessionVersion() === version && this.currentUser()?.id === userId) {
      this.publishSession(null);
    }
  }

  /** Publishes a server-confirmed profile update without restarting account-scoped subscriptions. */
  acceptProfileUpdate(user: CurrentUser, expectedUserId: string, expectedVersion: number): boolean {
    if (this.currentUser()?.id !== expectedUserId || this.sessionVersion() !== expectedVersion) return false;
    this.publishSession(user);
    return true;
  }

  private publishSession(user: CurrentUser | null): void {
    const previousUserId = this.currentUser()?.id ?? null;
    this.currentUser.set(user);
    // Profile refreshes for the same account must not restart user-scoped pollers.
    if (previousUserId !== (user?.id ?? null)) this.sessionVersion.update(version => version + 1);
  }
}
