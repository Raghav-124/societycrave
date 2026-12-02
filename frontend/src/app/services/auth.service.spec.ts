import { TestBed } from '@angular/core/testing';
import { provideHttpClient, withXsrfConfiguration } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { AuthService } from './auth.service';

describe('AuthService', () => {
  let service: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    document.cookie = 'SC-XSRF-TOKEN=; Max-Age=0; Path=/';
    TestBed.configureTestingModule({
      providers: [
        AuthService,
        provideHttpClient(withXsrfConfiguration({ cookieName: 'SC-XSRF-TOKEN', headerName: 'X-XSRF-TOKEN' })),
        provideHttpClientTesting()
      ]
    });
    service = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('loads the verified current session', () => {
    service.loadCurrentUser().subscribe();
    const request = http.expectOne('/api/auth/me');
    expect(request.request.withCredentials).toBe(true);
    request.flush({ id: '1', email: 'person@example.com', displayName: 'Person', onboardingStatus: 'ONBOARDING_REQUIRED' });
    expect(service.currentUser()?.email).toBe('person@example.com');
  });

  it('marks unauthenticated state when the session is not found', () => {
    service.loadCurrentUser().subscribe({ error: () => undefined });
    const request = http.expectOne('/api/auth/me');
    request.flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(service.currentUser()).toBeNull();
    expect(service.loading()).toBe(false);
    expect(service.initialized()).toBe(true);
  });

  it('waits for the Identity CSRF initialization endpoint after OAuth session resolution', async () => {
    const initialized = service.initialize();
    const session = http.expectOne('/api/auth/me');
    session.flush({ id: '1', email: 'person@example.com', displayName: 'Person', onboardingStatus: 'ACTIVE_MEMBERSHIP' });

    const csrf = http.expectOne('/api/auth/csrf');
    expect(csrf.request.method).toBe('GET');
    expect(csrf.request.withCredentials).toBe(true);
    csrf.flush({ headerName: 'X-XSRF-TOKEN', parameterName: '_csrf', token: 'masked-test-value' });

    await expect(initialized).resolves.toMatchObject({ id: '1', email: 'person@example.com' });
  });

  it('can log out on the first post-authorization attempt after CSRF initialization completes', async () => {
    const initialized = service.initialize();
    http.expectOne('/api/auth/me').flush({ id: '1', email: 'person@example.com', displayName: 'Person', onboardingStatus: 'ACTIVE_MEMBERSHIP' });
    http.expectOne('/api/auth/csrf').flush({ token: 'masked-test-value' });
    // HttpTestingController does not apply Set-Cookie; the Identity MockMvc test covers server issuance.
    document.cookie = 'SC-XSRF-TOKEN=oauth-csrf-token; Path=/';
    await initialized;

    service.logout().subscribe();
    http.expectOne('/api/auth/csrf').flush({ token: 'fresh-masked-test-value' });
    const logout = http.expectOne('/api/auth/logout');
    expect(logout.request.headers.get('X-XSRF-TOKEN')).toBe('oauth-csrf-token');
    logout.flush(null);
    expect(service.currentUser()).toBeNull();
    document.cookie = 'SC-XSRF-TOKEN=; Max-Age=0; Path=/';
  });

  it('shares a pending logout so concurrent callers issue one POST', () => {
    document.cookie = 'SC-XSRF-TOKEN=logout-csrf-token; Path=/';
    service.logout().subscribe();
    service.logout().subscribe();
    http.expectOne('/api/auth/csrf').flush({ token: 'masked-test-value' });
    const logout = http.expectOne('/api/auth/logout');
    logout.flush(null);
    expect(service.currentUser()).toBeNull();
    document.cookie = 'SC-XSRF-TOKEN=; Max-Age=0; Path=/';
  });

  it('initializes CSRF, logs in through the local fixture endpoint and loads its issued session', () => {
    const result: string[] = [];
    // HttpTestingController does not apply Set-Cookie from the CSRF response to document.cookie.
    document.cookie = 'SC-XSRF-TOKEN=dev41-login-csrf; Path=/';
    service.loginAsLocalTestIdentity('CHEF').subscribe(user => result.push(user.id));
    http.expectOne('/api/auth/csrf').flush({ token: 'masked-before-login' });

    const login = http.expectOne('/api/dev/test-auth/login');
    expect(login.request.method).toBe('POST');
    expect(login.request.body).toEqual({ identity: 'CHEF' });
    expect(login.request.withCredentials).toBe(true);
    expect(login.request.headers.get('X-XSRF-TOKEN')).toBe('dev41-login-csrf');
    login.flush(null);

    http.expectOne('/api/auth/me').flush({
      id: 'test-chef-id', email: 'dev41-chef@invalid.local', displayName: 'Test Chef', role: 'RESIDENT',
      onboardingStatus: 'ACTIVE_MEMBERSHIP',
    });
    http.expectOne('/api/auth/csrf').flush({ token: 'masked-after-login' });
    expect(result).toEqual(['test-chef-id']);
    expect(service.currentUser()?.role).toBe('RESIDENT');
    document.cookie = 'SC-XSRF-TOKEN=; Max-Age=0; Path=/';
  });

  it('shares a pending local login so rapid clicks cannot create competing sessions', () => {
    document.cookie = 'SC-XSRF-TOKEN=dev41-shared-csrf; Path=/';
    service.loginAsLocalTestIdentity('RESIDENT').subscribe();
    service.loginAsLocalTestIdentity('CHEF').subscribe();
    http.expectOne('/api/auth/csrf').flush({ token: 'masked' });
    const login = http.expectOne('/api/dev/test-auth/login');
    expect(login.request.body).toEqual({ identity: 'RESIDENT' });
    login.flush(null);
    http.expectOne('/api/auth/me').flush({ id: 'resident', email: 'dev41-resident@invalid.local', displayName: 'Test Resident', onboardingStatus: 'ACTIVE_MEMBERSHIP' });
    http.expectOne('/api/auth/csrf').flush({ token: 'masked-again' });
    document.cookie = 'SC-XSRF-TOKEN=; Max-Age=0; Path=/';
  });

  it('initializes a CSRF cookie even when the application starts without a login session', async () => {
    const initialized = service.initialize();
    http.expectOne('/api/auth/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    http.expectOne('/api/auth/csrf').flush({ token: 'masked-test-value' });

    await expect(initialized).resolves.toBeNull();
  });

  it('clears the current session after logout', () => {
    document.cookie = 'SC-XSRF-TOKEN=logout-csrf-token; Path=/';
    service.currentUser.set({ id: '1', email: 'person@example.com', displayName: 'Person', onboardingStatus: 'ACTIVE_MEMBERSHIP' });
    service.logout().subscribe();
    http.expectOne('/api/auth/csrf').flush({ token: 'masked-test-value' });
    const request = http.expectOne('/api/auth/logout');
    expect(request.request.method).toBe('POST');
    expect(request.request.withCredentials).toBe(true);
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('logout-csrf-token');
    request.flush(null);
    expect(service.currentUser()).toBeNull();
    document.cookie = 'SC-XSRF-TOKEN=; Max-Age=0; Path=/';
  });

  it('can load the next authenticated session after logout clears local auth state', () => {
    document.cookie = 'SC-XSRF-TOKEN=logout-csrf-token; Path=/';
    service.currentUser.set({ id: '1', email: 'person@example.com', displayName: 'Person', onboardingStatus: 'ACTIVE_MEMBERSHIP' });
    service.logout().subscribe();
    http.expectOne('/api/auth/csrf').flush({ token: 'masked-test-value' });
    http.expectOne('/api/auth/logout').flush(null);
    expect(service.currentUser()).toBeNull();

    service.loadCurrentUser().subscribe();
    http.expectOne('/api/auth/me').flush({ id: '2', email: 'next@example.com', displayName: 'Next', onboardingStatus: 'ONBOARDING_REQUIRED' });
    expect(service.currentUser()?.email).toBe('next@example.com');
    document.cookie = 'SC-XSRF-TOKEN=; Max-Age=0; Path=/';
  });

  it('ignores a profile response from a session that has since logged out or changed users', () => {
    service.currentUser.set({ id: 'first', email: 'first@example.com', displayName: 'First', onboardingStatus: 'ACTIVE_MEMBERSHIP' });
    service.sessionVersion.set(3);
    const staleProfile = { id: 'first', email: 'first@example.com', displayName: 'Updated', onboardingStatus: 'ACTIVE_MEMBERSHIP' as const };
    service.currentUser.set(null);
    service.sessionVersion.set(4);
    expect(service.acceptProfileUpdate(staleProfile, 'first', 3)).toBe(false);
    service.currentUser.set({ id: 'second', email: 'second@example.com', displayName: 'Second', onboardingStatus: 'ACTIVE_MEMBERSHIP' });
    service.sessionVersion.set(5);
    expect(service.acceptProfileUpdate(staleProfile, 'first', 3)).toBe(false);
    expect(service.currentUser()?.id).toBe('second');
  });
});
