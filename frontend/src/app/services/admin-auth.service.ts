import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, catchError, finalize, shareReplay, switchMap, tap, throwError } from 'rxjs';

export type AdminRole = 'ADMIN' | 'MARKETPLACE_ADMIN';
export interface AdminIdentity { id: string; username: string; role: AdminRole; mustChangePassword: boolean; lastSuccessfulLoginAt: string | null; }
export interface AdminAccount extends AdminIdentity { active: boolean; createdAt: string; updatedAt: string; }
export interface AdminAccountAudit { id: string; actorAdminId: string | null; actorUsername: string | null; action: string; targetUsername: string | null; outcome: string; createdAt: string; }

/** Keeps the separate administrator cookie server-side and never copies it into browser storage. */
@Injectable({ providedIn: 'root' })
export class AdminAuthService {
  private readonly http = inject(HttpClient);
  readonly currentAdmin = signal<AdminIdentity | null>(null);
  readonly initialized = signal(false);
  private request$: Observable<AdminIdentity> | null = null;

  loadCurrentAdmin(): Observable<AdminIdentity> {
    if (this.request$) return this.request$;
    this.request$ = this.http.get<AdminIdentity>('/api/admin/auth/me', { withCredentials: true }).pipe(
      tap(admin => this.currentAdmin.set(admin)),
      catchError(error => { this.currentAdmin.set(null); return throwError(() => error); }),
      finalize(() => { this.initialized.set(true); this.request$ = null; }),
      shareReplay({ bufferSize: 1, refCount: false }),
    );
    return this.request$;
  }

  login(username: string, password: string): Observable<AdminIdentity> {
    return this.http.get<unknown>('/api/auth/csrf', { withCredentials: true }).pipe(
      switchMap(() => this.http.post<AdminIdentity>('/api/admin/auth/login', { username, password }, { withCredentials: true })),
      tap(admin => this.currentAdmin.set(admin)),
    );
  }

  changePassword(currentPassword: string, newPassword: string): Observable<AdminIdentity> {
    return this.http.post<AdminIdentity>('/api/admin/auth/password', { currentPassword, newPassword }, { withCredentials: true })
      .pipe(tap(admin => this.currentAdmin.set(admin)));
  }

  logout(): Observable<void> {
    return this.http.post<void>('/api/admin/auth/logout', {}, { withCredentials: true }).pipe(
      tap(() => this.currentAdmin.set(null)),
      catchError(error => { this.currentAdmin.set(null); return throwError(() => error); }),
    );
  }

  accounts(): Observable<AdminAccount[]> { return this.http.get<AdminAccount[]>('/api/admin/accounts', { withCredentials: true }); }
  accountAudit(): Observable<AdminAccountAudit[]> { return this.http.get<AdminAccountAudit[]>('/api/admin/accounts/audit', { withCredentials: true }); }
  createMarketplaceAdmin(username: string, temporaryPassword: string): Observable<AdminAccount> {
    return this.http.post<AdminAccount>('/api/admin/accounts', { username, temporaryPassword }, { withCredentials: true });
  }
  resetMarketplacePassword(username: string, temporaryPassword: string): Observable<AdminAccount> {
    return this.http.post<AdminAccount>(`/api/admin/accounts/${encodeURIComponent(username)}/password-reset`, { temporaryPassword }, { withCredentials: true });
  }
  setMarketplaceAdminActive(username: string, active: boolean): Observable<AdminAccount> {
    return this.http.patch<AdminAccount>(`/api/admin/accounts/${encodeURIComponent(username)}/activation`, { active }, { withCredentials: true });
  }
}
