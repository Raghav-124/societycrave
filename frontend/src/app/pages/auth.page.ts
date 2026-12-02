import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../services/auth.service';
import { BrandComponent } from '../components/brand.component';
import { AUTH_PAGE_TEMPLATE } from '../../environments/environment';

type AuthMode = 'login' | 'signup';

@Component({
  standalone: true,
  imports: [CommonModule, RouterLink, BrandComponent],
  template: AUTH_PAGE_TEMPLATE,
  styles: []
})
export class AuthPage {
  private readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  readonly mode = (this.route.snapshot.data['mode'] ?? 'login') as AuthMode;
  readonly isSigningIn = signal(false);
  readonly localLoginRole = signal<'RESIDENT' | 'CHEF' | null>(null);
  readonly localLoginError = signal('');
  readonly oauthError = this.route.snapshot.queryParamMap.has('error')
    ? 'Google sign-in was not completed. Please try again.'
    : '';

  googleSignIn() {
    if (this.isSigningIn()) return;
    this.isSigningIn.set(true);
    this.auth.startGoogleSignIn();
  }

  localTestSignIn(identity: 'RESIDENT' | 'CHEF'): void {
    if (this.localLoginRole()) return;
    this.localLoginRole.set(identity);
    this.localLoginError.set('');
    this.auth.loginAsLocalTestIdentity(identity).subscribe({
      next: user => this.router.navigateByUrl(identity === 'CHEF' ? '/chef' :
        user.onboardingStatus === 'ACTIVE_MEMBERSHIP' ? '/' : '/join'),
      error: () => {
        this.localLoginRole.set(null);
        this.localLoginError.set('Local development sign-in is unavailable right now. Try again later.');
      },
    });
  }

}
