import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { AdminAuthService } from '../services/admin-auth.service';
import { AdminLoginPage } from './admin-login.page';

describe('AdminLoginPage', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AdminLoginPage], providers: [provideRouter([]), { provide: AdminAuthService,
        useValue: { login: vi.fn(() => of({ id: 'a', username: 'root', role: 'ADMIN', mustChangePassword: false, lastSuccessfulLoginAt: null })) } }],
    }).compileComponents();
  });

  it('provides username/password authentication without a Google option', () => {
    const fixture = TestBed.createComponent(AdminLoginPage); fixture.detectChanges();
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Administrator sign in');
    expect(text).not.toContain('Continue with Google');
    expect(fixture.nativeElement.querySelector('input[autocomplete="username"]')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('input[autocomplete="current-password"]')).not.toBeNull();
  });

  it('marks both administrator credentials as required', () => {
    const fixture = TestBed.createComponent(AdminLoginPage); fixture.detectChanges();
    expect((fixture.nativeElement.querySelector('#username') as HTMLInputElement).required).toBe(true);
    expect((fixture.nativeElement.querySelector('#password') as HTMLInputElement).required).toBe(true);
  });

  it('toggles password visibility accessibly', () => {
    const fixture = TestBed.createComponent(AdminLoginPage); fixture.detectChanges();
    const toggle = fixture.nativeElement.querySelector('.password-field button') as HTMLButtonElement;
    toggle.click(); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('#password').type).toBe('text');
    expect(toggle.getAttribute('aria-pressed')).toBe('true');
    expect(toggle.classList.contains('password-toggle')).toBe(true);
  });
});
