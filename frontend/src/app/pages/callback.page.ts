import { CommonModule } from '@angular/common';
import { Component, inject } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../services/auth.service';
import { BrandComponent } from '../components/brand.component';

/** Waits for Identity to confirm its HttpOnly session before routing a Google OAuth return. */
@Component({ standalone: true, imports: [CommonModule, RouterLink, BrandComponent], template: `<main class="callback"><app-brand /><div class="loader" *ngIf="state === 'loading'"></div><h1 class="serif">{{ state === 'success' ? 'You are signed in.' : state === 'error' ? 'Sign-in needs another try.' : 'Setting your table...' }}</h1><p>{{ message }}</p><a *ngIf="state !== 'loading'" routerLink="/login">{{ state === 'success' ? 'Continue to SocietyCrave' : 'Return to sign in' }}</a></main>`, styles: [`.callback{min-height:100vh;display:grid;place-content:center;text-align:center;gap:12px}.callback p{color:var(--sc-muted)}.callback a{color:var(--sc-brand);font-weight:700}.loader{width:34px;height:34px;border:3px solid #eadfd8;border-top-color:var(--sc-brand);border-radius:50%;animation:spin .8s linear infinite;margin:auto}@keyframes spin{to{transform:rotate(360deg)}}`] })
export class CallbackPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  state: 'loading' | 'success' | 'error' = 'loading';
  message = 'Finishing your secure sign-in.';

  constructor() {
    if (this.route.snapshot.queryParamMap.has('error')) {
      this.fail('Google sign-in was not completed.');
      return;
    }
    // The application initializer has already verified the callback session and initialized CSRF.
    const user = this.auth.currentUser();
    if (!user) {
      this.fail('We could not verify your session. Please try again.');
      return;
    }
    this.state = 'success';
    this.message = 'Your secure session is ready.';
    setTimeout(() => this.router.navigateByUrl(
      user.onboardingStatus === 'ACTIVE_MEMBERSHIP' ? '/' : '/join'
    ), 700);
  }

  private fail(message: string) {
    this.state = 'error';
    this.message = message;
  }
}
