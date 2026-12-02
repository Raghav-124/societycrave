import { CommonModule } from '@angular/common';
import { Component, effect, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { EMPTY, catchError, switchMap, timer } from 'rxjs';
import { AuthService } from '../services/auth.service';
import { ApiService } from '../services/api.service';
import { AvatarComponent } from './avatar.component';
import { ThemePreference, ThemeService } from '../services/theme.service';
import { SocietyContextService } from '../services/society-context.service';

@Component({
  selector: 'app-account-menu',
  standalone: true,
  imports: [CommonModule, RouterLink, AvatarComponent],
  template: `
    @if (notificationError()) { <p class="session-notice" role="alert">{{ notificationError() }}</p> }
    @if (auth.loading()) { <span class="loading" aria-label="Checking session">…</span> }
    @else if (auth.currentUser(); as user) {
      <details class="menu" (toggle)="onMenuToggle($event)"><summary><app-avatar [displayName]="user.displayName || user.email" [photoUrl]="user.profilePhotoUrl || null" [preference]="user.avatarPreference || 'AUTO'" [size]="34" /><span class="identity"><span class="name">{{ user.displayName || user.email }}</span><small class="role">{{ roleLabel(user.role) }}@if (chefAvailable()) { · {{ mode() === 'chef' ? 'Chef' : 'Resident' }} mode }</small></span><span aria-hidden="true">⌄</span></summary>
        <div class="items"><a routerLink="/profile">View profile</a><a routerLink="/orders">My orders</a><a routerLink="/inbox">Inbox & saved @if(unread()){<span class="badge">{{unread()}}</span>}</a><a routerLink="/assistant">SocietyCrave assistant</a>
          @if (chefAvailable()) { <button type="button" class="mode-switch" (click)="switchMode()">{{ mode() === 'chef' ? 'Switch to resident mode' : 'Switch to chef mode' }}</button> }
          @else { <a routerLink="/chef">Become a chef</a> }
          <label class="theme-choice">Appearance<select [value]="theme.preference()" (change)="setThemeFromEvent($event)"><option value="system">System</option><option value="light">Light</option><option value="dark">Dark</option></select></label>
          <button type="button" (click)="logout()" [disabled]="loggingOut()">{{ loggingOut() ? 'Logging out…' : 'Log out' }}</button>@if (notificationError()) { <p role="alert">{{ notificationError() }}</p> }@if (error()) { <p role="alert">{{ error() }}</p> }</div>
      </details>
    } @else { <a class="login" routerLink="/login">Log in →</a> }
  `,
  styles: [`
    :host{display:inline-block}.menu{position:relative}.menu summary{list-style:none;display:flex;align-items:center;gap:8px;cursor:pointer;font-weight:700;color:var(--sc-brand)}.menu summary::-webkit-details-marker{display:none}.identity{display:grid;min-width:0;gap:2px}.name{max-width:180px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.role{color:var(--sc-muted);font-size:.68rem;font-weight:600}.items{position:absolute;z-index:1000;right:0;top:calc(100% + 10px);min-width:240px;padding:8px;background:var(--sc-surface);border:1px solid var(--sc-line);border-radius:12px;box-shadow:0 12px 30px #241d1c20;display:grid}.items a,.items button{background:transparent;border:0;text-align:left;padding:11px 12px;border-radius:7px;color:var(--sc-ink);font:inherit;cursor:pointer}.items a:hover,.items button:hover{background:var(--sc-surface-soft)}.items p{margin:8px;color:var(--sc-danger);font-size:.8rem}.items button:disabled{opacity:.55}.theme-choice{display:grid;gap:5px;padding:9px 12px;color:var(--sc-muted);font-size:.8rem}.theme-choice select{width:100%;padding:8px;border:1px solid var(--sc-line);border-radius:7px;background:var(--sc-surface);color:var(--sc-ink);font:inherit}.loading{color:var(--sc-muted)}.login{color:var(--sc-brand);font-weight:700}.badge{margin-left:5px;padding:2px 6px;border-radius:99px;background:var(--sc-brand);color:#fff;font-size:.68rem}:host-context(.dashboard-header) .menu summary,:host-context(.dashboard-header) .menu summary .role{color:#fff}:host-context(.dashboard-header) .menu summary .role{opacity:.82}@media(max-width:480px){.name{max-width:110px}.items{position:fixed;top:70px;right:10px;max-width:calc(100vw - 20px)}}
  `],
})
/** Displays session actions; logout clears Identity's session and access cookie on the server. */
export class AccountMenuComponent {
  readonly auth = inject(AuthService);
  private readonly api=inject(ApiService);
  private readonly router = inject(Router);
  readonly theme = inject(ThemeService);
  private readonly societyContext = inject(SocietyContextService);
  readonly loggingOut = signal(false);
  readonly error = signal('');
  readonly unread=signal(0);
  readonly notificationError=signal('');
  readonly chefAvailable=signal(false);
  readonly mode=signal<'resident'|'chef'>('resident');
  private chefCheckSession = '';

  constructor(){
    effect(onCleanup => {
      const user = this.auth.currentUser();
      const version = this.auth.sessionVersion();
      const societyId = this.societyContext.activeSocietyId();
      this.unread.set(0);
      if (!user) { this.societyContext.clearSession(); return; }

      this.notificationError.set('');
      const poll = timer(0, 60000).pipe(
        switchMap(() => this.api.unreadNotifications().pipe(catchError((failure: { status?: number }) => {
          if (this.auth.currentUser()?.id === user.id && this.auth.sessionVersion() === version
            && this.societyContext.activeSocietyId() === societyId) {
            if (failure.status === 401) {
              this.notificationError.set('Your session expired. Sign in again to refresh notifications.');
              this.auth.expireSession(user.id, version);
            } else {
              this.notificationError.set('Notifications are temporarily unavailable. Please try again shortly.');
            }
          }
          return EMPTY;
        })))
      ).subscribe(value => {
        // Unsubscribe cancels HttpClient requests; the version check also rejects a late response
        // from a previous login if the same account signs in again before it arrives.
        if (this.auth.currentUser()?.id === user.id && this.auth.sessionVersion() === version
          && this.societyContext.activeSocietyId() === societyId) {
          this.unread.set(value.count);
        }
      });
      onCleanup(() => poll.unsubscribe());
    });
  }

  onMenuToggle(event: Event): void {
    if (!(event.currentTarget instanceof HTMLDetailsElement) || !event.currentTarget.open) return;
    const user = this.auth.currentUser();
    if (!user) return;
    const version = this.auth.sessionVersion();
    const sessionKey = `${user.id}:${version}`;
    if (this.chefCheckSession === sessionKey) return;
    this.chefCheckSession = sessionKey;
    this.chefAvailable.set(false);
    this.mode.set('resident');
    this.api.chef().subscribe({
      next: () => {
        if (this.auth.currentUser()?.id !== user.id || this.auth.sessionVersion() !== version) return;
        this.chefAvailable.set(true);
        try { this.mode.set(localStorage.getItem(this.modeKey(user.id)) === 'chef' ? 'chef' : 'resident'); }
        catch { this.mode.set('resident'); }
      },
      error: () => { /* A missing or unavailable chef profile never grants chef navigation. */ },
    });
  }

  switchMode(): void {
    const user = this.auth.currentUser();
    if (!user || !this.chefAvailable()) return;
    const next = this.mode() === 'chef' ? 'resident' : 'chef';
    this.mode.set(next);
    try { localStorage.setItem(this.modeKey(user.id), next); } catch { /* Navigation still works if preference storage is unavailable. */ }
    void this.router.navigateByUrl(next === 'chef' ? '/chef/dashboard' : '/dashboard');
  }

  setThemeFromEvent(event: Event): void {
    if (!(event.target instanceof HTMLSelectElement)) return;
    const value = event.target.value;
    if (value === 'system' || value === 'light' || value === 'dark') this.theme.setPreference(value as ThemePreference);
  }

  private modeKey(userId: string): string { return `societycrave.mode.${userId}`; }

  roleLabel(role?: string): string {
    if (role === 'ADMIN' || role === 'MARKETPLACE_ADMIN') return 'Administrator';
    return 'Resident';
  }

  logout(): void {
    if (this.loggingOut()) return;
    this.loggingOut.set(true);
    this.error.set('');
    this.notificationError.set('');
    this.auth.logout().subscribe({
      next: () => this.router.navigateByUrl('/'),
      error: () => { this.error.set('Log out failed. Please retry.'); this.loggingOut.set(false); },
    });
  }
}
