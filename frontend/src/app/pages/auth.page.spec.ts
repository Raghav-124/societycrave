import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter, Router } from '@angular/router';
import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AuthService, CurrentUser } from '../services/auth.service';
import { AuthPage } from './auth.page';

describe('AuthPage', () => {
  let fixture: ComponentFixture<AuthPage>;
  const auth = {
    startGoogleSignIn: vi.fn(),
    loginAsLocalTestIdentity: vi.fn(),
  };

  beforeEach(() => {
    auth.startGoogleSignIn.mockReset();
    auth.loginAsLocalTestIdentity.mockReset();
    TestBed.configureTestingModule({
      imports: [AuthPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: AuthService, useValue: auth },
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              data: { mode: 'signup' },
              queryParamMap: new URLSearchParams()
            }
          }
        }
      ]
    });
    vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    fixture = TestBed.createComponent(AuthPage);
    fixture.detectChanges();
  });

  it('renders the signup experience and two separate local test identities in the development template', () => {
    expect(fixture.nativeElement.textContent).toContain('Create your account.');
    expect(fixture.nativeElement.textContent).toContain('Join your society’s homemade food community.');
    expect(fixture.nativeElement.textContent).toContain('After Google authentication, choose your society and set up your membership.');
    expect(fixture.nativeElement.textContent).toContain('Already have an account?');
    expect(fixture.nativeElement.textContent).toContain('Continue as Test Resident');
    expect(fixture.nativeElement.textContent).toContain('Continue as Test Chef');
    expect(fixture.nativeElement.querySelectorAll('app-brand')).toHaveLength(1);
    expect(fixture.nativeElement.querySelector('.legal-copy a')?.getAttribute('href')).toBe('/terms');
    expect(fixture.nativeElement.querySelectorAll('.legal-copy a')[1]?.getAttribute('href')).toBe('/privacy');
  });

  it('does not render password authentication controls', () => {
    expect(fixture.nativeElement.querySelector('input[type="password"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('.google-button').textContent).toContain('Continue with Google');
  });

  it('routes Test Chef through the existing chef onboarding using the selected identity', () => {
    const chef: CurrentUser = {
      id: 'test-chef', email: 'dev41-chef@invalid.local', displayName: 'Test Chef',
      role: 'RESIDENT', onboardingStatus: 'ACTIVE_MEMBERSHIP',
    };
    auth.loginAsLocalTestIdentity.mockReturnValue(of(chef));

    fixture.componentInstance.localTestSignIn('CHEF');

    expect(auth.loginAsLocalTestIdentity).toHaveBeenCalledWith('CHEF');
    expect(TestBed.inject(Router).navigateByUrl).toHaveBeenCalledWith('/chef');
  });

  it('prevents a second identity switch while the first sign-in is pending', () => {
    const pending = new Subject<CurrentUser>();
    auth.loginAsLocalTestIdentity.mockReturnValue(pending.asObservable());
    fixture.componentInstance.localTestSignIn('RESIDENT');
    fixture.componentInstance.localTestSignIn('CHEF');
    expect(auth.loginAsLocalTestIdentity).toHaveBeenCalledTimes(1);
    expect(fixture.componentInstance.localLoginRole()).toBe('RESIDENT');
    pending.next({ id: 'resident', email: 'dev41-resident@invalid.local', displayName: 'Test Resident', onboardingStatus: 'ACTIVE_MEMBERSHIP' });
    expect(TestBed.inject(Router).navigateByUrl).toHaveBeenCalledWith('/');
  });

  it('shows a helpful error if the opt-in endpoint is unavailable', () => {
    auth.loginAsLocalTestIdentity.mockReturnValue(throwError(() => ({ status: 404 })));
    fixture.componentInstance.localTestSignIn('RESIDENT');
    expect(fixture.componentInstance.localLoginRole()).toBeNull();
    expect(fixture.componentInstance.localLoginError()).toContain('unavailable right now');
  });
});
