import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { signal } from '@angular/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it } from 'vitest';
import { adminGuard, adminPasswordGuard, superAdminGuard } from './auth.guard';
import { AdminAuthService, AdminIdentity } from '../services/admin-auth.service';

const state = { url: '/admin/dashboard' } as never;
const superAdmin: AdminIdentity = { id: '1', username: 'root', role: 'ADMIN', mustChangePassword: false, lastSuccessfulLoginAt: null };
const marketAdmin: AdminIdentity = { id: '2', username: 'market', role: 'MARKETPLACE_ADMIN', mustChangePassword: false, lastSuccessfulLoginAt: null };

describe('administrator route guards', () => {
  const currentAdmin = signal<AdminIdentity | null>(null);
  const initialized = signal(true);
  const auth = { currentAdmin, initialized, loadCurrentAdmin: () => throwError(() => ({ status: 401 })) };

  beforeEach(() => {
    currentAdmin.set(null);
    initialized.set(true);
    TestBed.configureTestingModule({ providers: [provideRouter([]), { provide: AdminAuthService, useValue: auth }] });
  });

  it('allows either dedicated administrator role and redirects temporary credentials to rotation', () => {
    currentAdmin.set(superAdmin);
    expect(TestBed.runInInjectionContext(() => adminGuard({} as never, state))).toBe(true);
    currentAdmin.set(marketAdmin);
    expect(TestBed.runInInjectionContext(() => adminGuard({} as never, state))).toBe(true);
    currentAdmin.set({ ...marketAdmin, mustChangePassword: true });
    const result = TestBed.runInInjectionContext(() => adminGuard({} as never, state));
    expect(TestBed.inject(Router).serializeUrl(result as never)).toBe('/admin/password');
  });

  it('sends unauthenticated visitors only to the separate administrator login', () => {
    const result = TestBed.runInInjectionContext(() => adminGuard({} as never, state));
    expect(TestBed.inject(Router).serializeUrl(result as never)).toBe('/admin/login?returnUrl=%2Fadmin%2Fdashboard');
  });

  it('restricts account management to Super Admin', () => {
    currentAdmin.set(marketAdmin);
    const result = TestBed.runInInjectionContext(() => superAdminGuard({} as never, state));
    expect(TestBed.inject(Router).serializeUrl(result as never)).toBe('/admin/dashboard');
    currentAdmin.set(superAdmin);
    expect(TestBed.runInInjectionContext(() => superAdminGuard({} as never, state))).toBe(true);
  });

  it('allows an authenticated temporary-password session on the password screen', () => {
    currentAdmin.set({ ...marketAdmin, mustChangePassword: true });
    expect(TestBed.runInInjectionContext(() => adminPasswordGuard({} as never, { url: '/admin/password' } as never))).toBe(true);
  });
});
