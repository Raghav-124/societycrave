import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Observable, of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';
import { ApiService, Chef } from '../services/api.service';
import { AuthService, CurrentUser } from '../services/auth.service';
import { AccountMenuComponent } from './account-menu.component';

describe('AccountMenuComponent logout', () => {
  const auth = {
    currentUser: signal<CurrentUser | null>({ id: 'user-1', email: 'resident@example.com', displayName: 'Resident', onboardingStatus: 'ACTIVE_MEMBERSHIP' }),
    sessionVersion: signal(1),
    loading: signal(false),
    logout: vi.fn(),
    expireSession: vi.fn((userId: string, version: number) => {
      if (auth.currentUser()?.id === userId && auth.sessionVersion() === version) {
        auth.currentUser.set(null);
        auth.sessionVersion.update(value => value + 1);
      }
    }),
  };
  const api = {
    unreadNotifications: vi.fn(() => of({ count: 0 })),
    chef: vi.fn<() => Observable<Chef>>(() => throwError(() => ({ status: 404 }))),
  };

  beforeEach(async () => {
    auth.logout.mockReset();
    auth.currentUser.set({ id: 'user-1', email: 'resident@example.com', displayName: 'Resident', onboardingStatus: 'ACTIVE_MEMBERSHIP' });
    auth.sessionVersion.set(1);
    auth.expireSession.mockClear();
    api.unreadNotifications.mockReturnValue(of({ count: 0 }));
    api.chef.mockReturnValue(throwError(() => ({ status: 404 })));
    await TestBed.configureTestingModule({
      imports: [AccountMenuComponent],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: auth },
        { provide: ApiService, useValue: api },
      ],
    }).compileComponents();
  });

  it('does not send duplicate logout requests while the first is pending', () => {
    const pending = new Subject<void>();
    auth.logout.mockReturnValue(pending.asObservable());
    const component = TestBed.createComponent(AccountMenuComponent).componentInstance;

    component.logout();
    component.logout();

    expect(auth.logout).toHaveBeenCalledTimes(1);
    expect(component.loggingOut()).toBe(true);
    pending.next();
    pending.complete();
  });

  it('shows the actual logout error and re-enables a deliberate retry', () => {
    auth.logout.mockReturnValue(throwError(() => new Error('forbidden')));
    const component = TestBed.createComponent(AccountMenuComponent).componentInstance;

    component.logout();

    expect(component.error()).toBe('Log out failed. Please retry.');
    expect(component.loggingOut()).toBe(false);
  });

  it('does not poll while signed out, stops on logout, and resumes after a later login', async () => {
    vi.useFakeTimers();
    try {
      auth.currentUser.set(null);
      const fixture = TestBed.createComponent(AccountMenuComponent);
      fixture.detectChanges();
      await vi.advanceTimersByTimeAsync(0);
      expect(api.unreadNotifications).not.toHaveBeenCalled();

      auth.currentUser.set({ id: 'user-1', email: 'resident@example.com', displayName: 'Resident', onboardingStatus: 'ACTIVE_MEMBERSHIP' });
      auth.sessionVersion.update(value => value + 1);
      fixture.detectChanges();
      await vi.advanceTimersByTimeAsync(0);
      expect(api.unreadNotifications).toHaveBeenCalledTimes(1);
      expect(fixture.componentInstance.unread()).toBe(0);

      auth.currentUser.set(null);
      auth.sessionVersion.update(value => value + 1);
      fixture.detectChanges();
      await vi.advanceTimersByTimeAsync(60000);
      expect(api.unreadNotifications).toHaveBeenCalledTimes(1);
      expect(fixture.componentInstance.unread()).toBe(0);

      auth.currentUser.set({ id: 'user-2', email: 'next@example.com', displayName: 'Next', onboardingStatus: 'ACTIVE_MEMBERSHIP' });
      auth.sessionVersion.update(value => value + 1);
      fixture.detectChanges();
      await vi.advanceTimersByTimeAsync(0);
      expect(api.unreadNotifications).toHaveBeenCalledTimes(2);
      fixture.destroy();
    } finally {
      vi.useRealTimers();
    }
  });

  it('cancels a pending count and ignores its late response after the session changes', async () => {
    vi.useFakeTimers();
    try {
      const pending = new Subject<{ count: number }>();
      api.unreadNotifications.mockReturnValue(pending.asObservable());
      const fixture = TestBed.createComponent(AccountMenuComponent);
      fixture.detectChanges();
      await vi.advanceTimersByTimeAsync(0);
      expect(api.unreadNotifications).toHaveBeenCalledTimes(1);

      auth.currentUser.set(null);
      auth.sessionVersion.update(value => value + 1);
      fixture.detectChanges();
      pending.next({ count: 9 });
      pending.complete();
      expect(fixture.componentInstance.unread()).toBe(0);
      fixture.destroy();
    } finally {
      vi.useRealTimers();
    }
  });

  it('surfaces an authenticated 401 and invalidates only the session that received it', async () => {
    vi.useFakeTimers();
    try {
      api.unreadNotifications.mockReturnValue(throwError(() => ({ status: 401 })));
      const fixture = TestBed.createComponent(AccountMenuComponent);
      fixture.detectChanges();
      await vi.advanceTimersByTimeAsync(0);
      expect(auth.expireSession).toHaveBeenCalledWith('user-1', 1);
      expect(fixture.componentInstance.notificationError()).toContain('session expired');
      expect(auth.currentUser()).toBeNull();
      fixture.destroy();
    } finally {
      vi.useRealTimers();
    }
  });

  it('shows the authenticated name, photo and applicable identity role in the account navigation', () => {
    auth.currentUser.set({
      id: 'admin-1', email: 'admin@example.com', displayName: 'Meera Sharma', role: 'ADMIN',
      profilePhotoUrl: '/api/auth/profile-photo?v=1', avatarPreference: 'AUTO', onboardingStatus: 'ACTIVE_MEMBERSHIP',
    });
    const fixture = TestBed.createComponent(AccountMenuComponent);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.name').textContent).toContain('Meera Sharma');
    expect(fixture.nativeElement.querySelector('.role').textContent).toContain('Administrator');
    expect(fixture.nativeElement.querySelector('app-avatar img').getAttribute('src')).toBe('/api/auth/profile-photo?v=1');
    fixture.destroy();
  });

  it('offers chef mode only after the backend confirms an eligible chef profile', () => {
    api.chef.mockReturnValue(of({
      id: 'chef-1', societyId: 'society-1', displayName: 'Home Kitchen', profilePhotoUrl: null,
      bio: '', cuisineSpecialties: '', foodCategories: '', pickupInstructions: '',
    }));
    const fixture = TestBed.createComponent(AccountMenuComponent);
    fixture.detectChanges();
    const router = TestBed.inject(Router);
    const navigation = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    const menu = fixture.nativeElement.querySelector('details') as HTMLDetailsElement;
    menu.open = true;
    menu.dispatchEvent(new Event('toggle'));

    expect(fixture.componentInstance.chefAvailable()).toBe(true);
    fixture.componentInstance.switchMode();

    expect(fixture.componentInstance.mode()).toBe('chef');
    expect(localStorage.getItem('societycrave.mode.user-1')).toBe('chef');
    expect(navigation).toHaveBeenCalledWith('/chef/dashboard');
    fixture.destroy();
  });
});
