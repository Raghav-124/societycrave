import { CommonModule } from '@angular/common';
import { Component, DestroyRef, HostListener, Input, ViewChild, ElementRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { Subject, distinctUntilChanged, map, switchMap, catchError, finalize, of, timer } from 'rxjs';
import { AdminAuthService } from '../services/admin-auth.service';
import { AdminConsoleService, AdminSearchResult } from '../services/admin-console.service';
import { ThemePreference, ThemeService } from '../services/theme.service';
import { BrandComponent } from './brand.component';

/** Shared, role-aware control-panel frame with a cancellable global command palette. */
@Component({
  selector: 'app-admin-shell',
  standalone: true,
  imports: [CommonModule, RouterLink, RouterLinkActive, BrandComponent],
  template: `
    <div class="admin-app" [class.drawer-open]="drawerOpen()">
      <button class="drawer-scrim" type="button" aria-label="Close navigation" (click)="drawerOpen.set(false)"></button>
      <aside class="sidebar" aria-label="Administration navigation">
        <div class="brand-row"><app-brand link="/admin/dashboard" [compact]="true" suffix="Admin" /><button class="icon-button collapse" type="button" (click)="drawerOpen.set(false)" aria-label="Close navigation">×</button></div>
        <div class="role-badge"><span class="role-dot"></span>{{ roleName() }}</div>
        <nav class="side-nav">
          <a routerLink="/admin/dashboard" routerLinkActive="active" (click)="closeDrawer()"><span aria-hidden="true">⌂</span>Overview</a>
          <a routerLink="/admin/dashboard#actions" (click)="closeDrawer()"><span aria-hidden="true">◷</span>Action centre</a>
          @if (isSuperAdmin()) {
            <p class="nav-heading">Community</p>
            <a routerLink="/admin/users" routerLinkActive="active" (click)="closeDrawer()">Residents</a>
            <a routerLink="/admin/societies" routerLinkActive="active" (click)="closeDrawer()">Societies</a>
            <a routerLink="/admin/memberships" routerLinkActive="active" (click)="closeDrawer()">Memberships</a>
          }
          <p class="nav-heading">Marketplace</p>
          <a routerLink="/admin/chefs" routerLinkActive="active" (click)="closeDrawer()">Home chefs</a>
          <a routerLink="/admin/listings" routerLinkActive="active" (click)="closeDrawer()">Food listings</a>
          <a routerLink="/admin/orders" routerLinkActive="active" (click)="closeDrawer()">Orders</a>
          <a routerLink="/admin/reviews" routerLinkActive="active" (click)="closeDrawer()">Reviews</a>
          <p class="nav-heading">Finance</p>
          <a routerLink="/admin/payments" routerLinkActive="active" (click)="closeDrawer()">Payments</a>
          <a routerLink="/admin/refunds" routerLinkActive="active" (click)="closeDrawer()">Refunds</a>
          <a routerLink="/admin/settlements" routerLinkActive="active" (click)="closeDrawer()">Settlements</a>
          <p class="nav-heading">Support</p>
          <a routerLink="/admin/complaints" routerLinkActive="active" (click)="closeDrawer()">Complaints</a>
          <p class="nav-heading">Administration</p>
          @if (isSuperAdmin()) { <a routerLink="/admin/accounts" routerLinkActive="active" (click)="closeDrawer()">Admin accounts</a> }
          <a routerLink="/admin/audit" routerLinkActive="active" (click)="closeDrawer()">Audit history</a>
        </nav>
        <div class="sidebar-footer">SocietyCrave · Administration</div>
      </aside>

      <div class="workspace">
        <header class="topbar">
          <button class="icon-button menu-button" type="button" (click)="drawerOpen.set(true)" aria-label="Open navigation">☰</button>
          <button class="global-search-trigger" type="button" (click)="openSearch()" aria-keyshortcuts="Meta+K Control+K">
            <span aria-hidden="true">⌕</span><span>Search residents, orders, chefs...</span><kbd>⌘ K</kbd>
          </button>
          <div class="top-actions">
            <label class="theme-select"><span class="sr-only">Theme</span><select [value]="theme.preference()" (change)="setTheme($event)"><option value="system">System</option><option value="light">Light</option><option value="dark">Dark</option></select></label>
            @if (auth.currentAdmin(); as admin) {
              <details class="profile-menu"><summary><span class="profile-avatar">{{ admin.username.slice(0,1).toUpperCase() }}</span><span class="profile-identity"><strong>{{admin.username}}</strong><small>{{roleName()}}</small></span><span aria-hidden="true">⌄</span></summary>
                <div class="profile-popover"><a routerLink="/admin/password">Change password</a><button type="button" (click)="logout()" [disabled]="loggingOut()">{{loggingOut()?'Logging out…':'Log out'}}</button></div>
              </details>
            }
          </div>
        </header>
        <div class="breadcrumb"><span>Administration</span><span aria-hidden="true">/</span><strong>{{ title || routeTitle() }}</strong></div>
        <main class="content"><ng-content /></main>
        <footer class="workspace-footer">© {{currentYear}} SocietyCrave · Administration</footer>
      </div>

      @if (searchOpen()) {
        <div class="palette-backdrop" (click)="closeSearch()" (keydown.escape)="closeSearch()">
          <section class="palette" role="dialog" aria-modal="true" aria-labelledby="palette-title" (click)="$event.stopPropagation()">
            <h2 id="palette-title">Search administration</h2>
            <label class="palette-input"><span aria-hidden="true">⌕</span><span class="sr-only">Search records</span><input #searchInput type="search" [value]="query()" (input)="searchChanged($event)" (keydown)="paletteKeydown($event)" placeholder="Name, society, order ID, payment reference..." autocomplete="off" maxlength="100"></label>
            <p class="palette-hint">Use arrows to move, Enter to open, Escape to close.</p>
            @if (searching()) { <p class="search-state" role="status">Searching authorized records…</p> }
            @if (searchError()) { <p class="search-error" role="alert">{{searchError()}}</p> }
            @if (searchPartial()) { <p class="search-state" role="status">Some administration data is unavailable. Results below are from the responding service.</p> }
            @if (query().trim().length >= 2 && !searching() && results().length === 0 && !searchError()) { <p class="search-state">No matching records.</p> }
            <div class="results" role="listbox" aria-label="Search results">
              @for (item of results(); track item.type + item.id; let i=$index) {
                <button type="button" role="option" [attr.aria-selected]="i===selectedIndex()" [class.selected]="i===selectedIndex()" (mouseenter)="selectedIndex.set(i)" (click)="openResult(item)">
                  <span class="result-type">{{typeName(item.type)}}</span><span class="result-copy"><strong>{{item.title}}</strong><small>{{item.detail}}</small></span><span aria-hidden="true">↗</span>
                </button>
              }
            </div>
          </section>
        </div>
      }
    </div>
  `,
})
export class AdminShellComponent {
  @Input() title = '';
  @ViewChild('searchInput') searchInput?: ElementRef<HTMLInputElement>;
  readonly auth = inject(AdminAuthService);
  readonly theme = inject(ThemeService);
  private readonly console = inject(AdminConsoleService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly searchTerms = new Subject<string>();
  readonly drawerOpen = signal(false);
  readonly searchOpen = signal(false);
  readonly query = signal('');
  readonly results = signal<AdminSearchResult[]>([]);
  readonly searching = signal(false);
  readonly searchError = signal('');
  readonly searchPartial = signal(false);
  readonly selectedIndex = signal(0);
  readonly loggingOut = signal(false);
  readonly currentYear = new Date().getFullYear();

  constructor() {
    this.searchTerms.pipe(
      map(value => value.trim()), distinctUntilChanged(),
      switchMap(value => {
        if (value.length < 2) { this.searching.set(false); return of({ result: null, failed: false, short: true }); }
        const role = this.auth.currentAdmin()?.role;
        if (!role) return of({ result: null, failed: true, short: false });
        this.searching.set(true); this.searchError.set(''); this.searchPartial.set(false);
        // Put the delay inside switchMap so typing or closing cancels both the timer and any older request immediately.
        return timer(220).pipe(switchMap(() => this.console.search(value, role).pipe(
          map(result => ({ result, failed: false, short: false })),
          catchError(() => of({ result: null, failed: true, short: false })),
        )),
          finalize(() => this.searching.set(false)),
        );
      }), takeUntilDestroyed(this.destroyRef),
    ).subscribe(value => {
      if (!value) return;
      if (value.short) return;
      if (value.failed || !value.result) { this.searchError.set('Search is temporarily unavailable. Please retry.'); this.results.set([]); return; }
      this.results.set([...value.result.results].sort((left, right) => left.type.localeCompare(right.type)));
      this.searchPartial.set(!value.result.marketplaceAvailable || !value.result.identityAvailable);
      this.selectedIndex.set(0); this.searching.set(false);
    });
    this.destroyRef.onDestroy(() => this.searchTerms.complete());
  }

  @HostListener('document:keydown', ['$event'])
  onShortcut(event: KeyboardEvent): void {
    if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') { event.preventDefault(); this.openSearch(); }
    else if (event.key === 'Escape' && this.searchOpen()) this.closeSearch();
  }

  roleName(): string { return this.auth.currentAdmin()?.role === 'ADMIN' ? 'Super Admin' : 'Marketplace Admin'; }
  isSuperAdmin(): boolean { return this.auth.currentAdmin()?.role === 'ADMIN'; }
  routeTitle(): string { return this.router.url.split('?')[0].split('/').filter(Boolean).at(-1)?.replaceAll('-', ' ') || 'Overview'; }
  closeDrawer(): void { this.drawerOpen.set(false); }
  openSearch(): void { this.query.set(''); this.results.set([]); this.searchError.set(''); this.searchPartial.set(false); this.searchOpen.set(true); setTimeout(() => this.searchInput?.nativeElement.focus()); }
  closeSearch(): void { this.searchOpen.set(false); this.searching.set(false); this.results.set([]); this.searchTerms.next(''); }
  searchChanged(event: Event): void {
    if (!(event.target instanceof HTMLInputElement)) return;
    const value = event.target.value; this.query.set(value); this.searchError.set(''); this.results.set([]);
    this.searching.set(value.trim().length >= 2); if (value.trim().length < 2) this.searching.set(false);
    this.searchTerms.next(value);
  }
  paletteKeydown(event: KeyboardEvent): void {
    if (event.key === 'ArrowDown') { event.preventDefault(); this.selectedIndex.update(value => Math.min(value + 1, this.results().length - 1)); }
    if (event.key === 'ArrowUp') { event.preventDefault(); this.selectedIndex.update(value => Math.max(value - 1, 0)); }
    if (event.key === 'Enter' && this.results().length) { event.preventDefault(); this.openResult(this.results()[this.selectedIndex()]); }
  }
  openResult(item: AdminSearchResult): void { this.closeSearch(); void this.router.navigate([item.route], { queryParams: { q: item.id } }); }
  typeName(type: string): string { return type.replaceAll('_', ' '); }
  setTheme(event: Event): void {
    const value = (event.target as HTMLSelectElement).value;
    if (value === 'system' || value === 'light' || value === 'dark') this.theme.setPreference(value as ThemePreference);
  }
  logout(): void {
    if (this.loggingOut()) return;
    this.loggingOut.set(true); this.auth.logout().subscribe({
      next: () => this.router.navigateByUrl('/admin/login'),
      error: () => { this.loggingOut.set(false); this.router.navigateByUrl('/admin/login'); },
    });
  }
}
