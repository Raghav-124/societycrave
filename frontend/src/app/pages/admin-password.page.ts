import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AdminAuthService } from '../services/admin-auth.service';

/** Forces temporary-password rotation before Marketplace administrative APIs are enabled. */
@Component({
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `<main class="password-page"><form (ngSubmit)="submit()" #form="ngForm"><p class="eyebrow">Account security</p><h1>Change your password</h1><p>A new password is required before administrative features are available.</p>
    <label for="current">Current temporary password</label><input id="current" name="current" type="password" [(ngModel)]="current" autocomplete="current-password" required />
    <label for="next">New password</label><input id="next" name="next" type="password" [(ngModel)]="next" autocomplete="new-password" minlength="14" maxlength="128" required aria-describedby="password-help" /><small id="password-help">Use at least 14 characters with upper and lower case letters, a number and a symbol.</small>
    <label for="confirm">Confirm new password</label><input id="confirm" name="confirm" type="password" [(ngModel)]="confirm" autocomplete="new-password" required />
    @if(error()){<p role="alert" class="error">{{error()}}</p>}<button [disabled]="form.invalid || busy() || next !== confirm">{{busy() ? 'Saving…' : 'Save password'}}</button></form></main>`,
  styles: [`:host{display:grid;min-height:100vh;place-items:center;background:var(--sc-page);color:var(--sc-ink)}.password-page{width:min(100%,520px);padding:24px}.password-page form{display:grid;gap:12px;padding:clamp(24px,5vw,40px);background:var(--sc-surface);border:1px solid var(--sc-line);border-radius:18px}.password-page input{padding:12px;border:1px solid var(--sc-line);border-radius:9px;background:var(--sc-surface);color:var(--sc-ink);font:inherit}.password-page button{padding:12px;border:0;border-radius:9px;background:var(--sc-brand);color:white;font-weight:700}.error{color:#b42318}.eyebrow{color:var(--sc-muted);text-transform:uppercase;letter-spacing:.12em;font-size:.75rem}`],
})
export class AdminPasswordPage {
  private readonly auth = inject(AdminAuthService);
  private readonly router = inject(Router);
  current = ''; next = ''; confirm = '';
  readonly busy = signal(false); readonly error = signal('');
  submit(): void {
    if (this.busy() || this.next !== this.confirm) return;
    this.busy.set(true); this.error.set('');
    this.auth.changePassword(this.current, this.next).subscribe({
      next: () => { this.current = ''; this.next = ''; this.confirm = ''; void this.router.navigateByUrl('/admin/dashboard'); },
      error: failure => { this.error.set(failure?.status === 400 ? 'Check the current password and new password requirements.' : 'Password could not be changed. Try again.'); this.busy.set(false); },
      complete: () => this.busy.set(false),
    });
  }
}
