import { TestBed } from '@angular/core/testing';
import { provideHttpClient, withXsrfConfiguration } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { AdminAuthService, AdminIdentity } from './admin-auth.service';

describe('AdminAuthService', () => {
  let http: HttpTestingController;
  let service: AdminAuthService;
  const admin = { id: 'admin-id', username: 'root', role: 'ADMIN' as const, mustChangePassword: false, lastSuccessfulLoginAt: null };
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(withXsrfConfiguration({ cookieName: 'SC-XSRF-TOKEN', headerName: 'X-XSRF-TOKEN' })), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController); service = TestBed.inject(AdminAuthService);
  });
  afterEach(() => http.verify());

  it('initializes CSRF before password login and stores only the returned account view', () => {
    let result: AdminIdentity | undefined;
    service.login('root', 'never-persist-this').subscribe(value => result = value);
    const csrf = http.expectOne('/api/auth/csrf');
    expect(csrf.request.withCredentials).toBe(true); csrf.flush({ token: 'not-stored' });
    const login = http.expectOne('/api/admin/auth/login');
    expect(login.request.method).toBe('POST');
    expect(login.request.withCredentials).toBe(true);
    login.flush(admin);
    expect(result).toEqual(admin);
    expect(service.currentAdmin()).toEqual(admin);
  });

  it('clears account state on logout and never writes a token to browser storage', () => {
    service.currentAdmin.set(admin);
    service.logout().subscribe();
    const request = http.expectOne('/api/admin/auth/logout');
    expect(request.request.withCredentials).toBe(true); request.flush(null);
    expect(service.currentAdmin()).toBeNull();
    expect(localStorage.getItem('SC_ADMIN_TOKEN')).toBeNull();
  });
});
