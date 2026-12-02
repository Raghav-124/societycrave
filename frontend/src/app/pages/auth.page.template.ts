export const AUTH_PAGE_TEMPLATE = `<main class="auth-page">
      <section class="auth-visual" aria-label="SocietyCrave homemade food">
        <app-brand [inverse]="true" />
        <div class="visual-copy">
          <p class="eyebrow">Good food, close to home</p>
          <h1 class="serif">Homemade meals,<br><em>right in your community.</em></h1>
          <p>Discover the recipes and people that make your neighbourhood feel like home.</p>
        </div>
        <div class="food-scene" aria-hidden="true">
          <div class="plate plate-large"><span>🍛</span></div>
        </div>
      </section>

      <section class="auth-panel">
        <div class="auth-content">
          <p class="eyebrow">{{ mode === 'login' ? 'Welcome back' : 'Join the community' }}</p>
          <h2 class="serif">{{ mode === 'login' ? 'Welcome back!' : 'Create your account.' }}</h2>
          <p class="supporting-text">
            {{ mode === 'login'
              ? 'Sign in to discover homemade food in your society.'
              : 'Join your society’s homemade food community. After Google authentication, choose your society and set up your membership.' }}
          </p>

          <div class="oauth-error" *ngIf="oauthError" role="alert">
            <span class="error-icon">!</span>
            <span>{{ oauthError }}</span>
          </div>

          <button
            type="button"
            class="google-button"
            [disabled]="isSigningIn()"
            (click)="googleSignIn()"
            aria-label="Continue with Google">
            <span class="google-icon" aria-hidden="true">G</span>
            <span>{{ isSigningIn() ? 'Connecting to Google…' : 'Continue with Google' }}</span>
            <span class="arrow" aria-hidden="true">{{ isSigningIn() ? '…' : '→' }}</span>
          </button>

          <section class="local-test-auth" aria-labelledby="local-test-heading">
            <p id="local-test-heading">Local development test identities</p>
            <button type="button" [disabled]="localLoginRole() !== null" (click)="localTestSignIn('RESIDENT')">
              {{ localLoginRole() === 'RESIDENT' ? 'Signing in…' : 'Continue as Test Resident' }}
            </button>
            <button type="button" [disabled]="localLoginRole() !== null" (click)="localTestSignIn('CHEF')">
              {{ localLoginRole() === 'CHEF' ? 'Signing in…' : 'Continue as Test Chef' }}
            </button>
            @if (localLoginError()) { <p role="alert">{{ localLoginError() }}</p> }
          </section>

          <div class="trust-note">
            <span class="lock-icon" aria-hidden="true">⌁</span>
            <span>Secure sign-in powered by Google. No password required.</span>
          </div>

          <p class="switch-copy">
            {{ mode === 'login' ? 'New to SocietyCrave?' : 'Already have an account?' }}
            <a [routerLink]="mode === 'login' ? '/signup' : '/login'">
              {{ mode === 'login' ? 'Create an account' : 'Login' }}
            </a>
          </p>
        </div>
        <p class="legal-copy">
          By continuing, you agree to SocietyCrave’s <a routerLink="/terms">Terms</a> and <a routerLink="/privacy">Privacy Policy</a>.
        </p>
      </section>
    </main>`;
