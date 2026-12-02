import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AdminAuthService } from '../services/admin-auth.service';
import { BrandComponent } from '../components/brand.component';

/** Dedicated administrator login; Google customer sign-in is intentionally not available here. */
@Component({
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, BrandComponent],
  template: `<main class="admin-login"><section class="login-card"><app-brand [compact]="true" /><p class="eyebrow">Secure administration</p><h1>Administrator sign in</h1><p>Use the administrator account issued for SocietyCrave operations.</p>
    <form (ngSubmit)="submit()" #form="ngForm"><label for="username">Username</label><input id="username" name="username" [(ngModel)]="username" required autocomplete="username" maxlength="64" />
      <label for="password">Password</label><div class="password-field"><input id="password" name="password" [(ngModel)]="password" required [type]="showPassword() ? 'text' : 'password'" autocomplete="current-password" /><button class="password-toggle" type="button" (click)="showPassword.update(value => !value)" [attr.aria-pressed]="showPassword()">{{ showPassword() ? 'Hide' : 'Show' }}</button></div>
      @if(error()){<p class="error" role="alert">{{error()}}</p>}<button class="submit" type="submit" [disabled]="form.invalid || loading()">{{loading() ? 'Signing in…' : 'Sign in'}}</button>
    </form><a routerLink="/login">Return to SocietyCrave customer login</a></section></main>`,
  styles: [`:host{display:block;min-height:100vh;background:var(--sc-page,#f0f0f3);color:var(--sc-ink,#252831)}.admin-login{min-height:100vh;display:grid;place-items:center;padding:24px}.login-card{width:min(100%,440px);background:var(--sc-surface,#f9f8fa);border:1px solid var(--sc-line,#dedee5);border-radius:20px;padding:clamp(24px,5vw,44px);box-shadow:0 16px 48px #31182518}.login-card h1{margin:8px 0}.login-card form{display:grid;gap:10px;margin:24px 0}.login-card input{min-width:0;padding:12px;border:1px solid var(--sc-line);border-radius:10px;background:var(--sc-surface);color:var(--sc-ink);font:inherit}.password-field{display:flex;gap:8px}.password-field input{flex:1}.password-field button,.submit{min-height:44px;border:0;border-radius:10px;padding:12px 16px;cursor:pointer;font:inherit}.password-field button{background:var(--sc-soft,#eadce2);color:#78253b}.submit{background:var(--sc-brand,#78253b);color:#fff;font-weight:700}.submit:disabled{background:var(--sc-line);color:var(--sc-muted);opacity:1;cursor:not-allowed}.submit:focus-visible,.password-toggle:focus-visible{outline:3px solid var(--sc-accent,#fb923c);outline-offset:3px}:host-context([data-theme="dark"]) .password-toggle{background:var(--sc-surface-soft);color:var(--sc-ink);border:1px solid var(--sc-line)}.error{color:#b42318}.eyebrow{text-transform:uppercase;letter-spacing:.12em;color:var(--sc-muted);font-size:.75rem}a{color:var(--sc-brand)}`],
})
export class AdminLoginPage {
  private readonly auth = inject(AdminAuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  username = '';
  password = '';
  readonly showPassword = signal(false);
  readonly loading = signal(false);
  readonly error = signal('');

  submit(): void {
    if (this.loading()) return;
    this.loading.set(true); this.error.set('');
    this.auth.login(this.username, this.password).subscribe({
      next: admin => { this.password = ''; void this.router.navigateByUrl(admin.mustChangePassword ? '/admin/password' : this.returnUrl()); },
      error: failure => { this.error.set(failure?.status === 429 ? 'Too many attempts. Wait a little before trying again.' : 'Username or password is incorrect.'); this.loading.set(false); },
      complete: () => this.loading.set(false),
    });
  }

  private returnUrl(): string {
    const value = this.route.snapshot.queryParamMap.get('returnUrl') || '/admin/dashboard';
    return value.startsWith('/admin/') && !value.startsWith('/admin/login') ? value : '/admin/dashboard';
  }
}
