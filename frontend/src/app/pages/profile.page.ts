import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { ApiService, Membership } from '../services/api.service';
import { AuthService } from '../services/auth.service';
import { AccountMenuComponent } from '../components/account-menu.component';
import { AvatarComponent } from '../components/avatar.component';
import { BrandComponent } from '../components/brand.component';
import { ProfilePhotoEditorComponent } from '../components/profile-photo-editor.component';
import { SocietyContextService } from '../services/society-context.service';

@Component({
  standalone: true,
  imports: [CommonModule, RouterLink, AccountMenuComponent, AvatarComponent, BrandComponent, ProfilePhotoEditorComponent],
  template: `
    <main class="profile-page">
      <header><app-brand link="/dashboard" /><nav aria-label="Account navigation"><a routerLink="/dashboard">Dashboard</a><app-account-menu /></nav></header>
      @if (photoOnboarding) {
        <p class="onboarding-note" role="status">Your society membership is active. Add a photo if you like, or skip this optional step.</p>
      }
      <section class="profile-card">
        <p class="eyebrow">Your account</p>
        <div class="identity">
          <app-avatar [displayName]="auth.currentUser()?.displayName || auth.currentUser()?.email || null"
            [photoUrl]="auth.currentUser()?.profilePhotoUrl || null" [preference]="auth.currentUser()?.avatarPreference || 'AUTO'" [size]="76" />
          <div><h1>{{ auth.currentUser()?.displayName || 'SocietyCrave member' }}</h1><p>{{ auth.currentUser()?.email }}</p><span class="role">{{ roleLabel() }}</span></div>
        </div>

        <app-profile-photo-editor [optionalStep]="photoOnboarding" (finished)="continueAfterPhotoStep()" />

        <h2>Joined societies</h2>
        @if (loading()) { <p role="status">Loading memberships…</p> }
        @else if (memberships().length === 0) { <p>You have no active society memberships.</p><a routerLink="/join">Find a society →</a> }
        @else {
          @for (membership of memberships(); track membership.id) {
            <article><div><strong>{{ membership.societyName }}</strong><small>{{ membership.locality }}, {{ membership.city }} · {{ membership.unitNumber }}</small>
              @if(context.activeSocietyId()===membership.societyId){<small class="active-context">Selected for browsing</small>}</div>
              <div class="membership-actions"><span class="badge">{{ membership.status }}</span>@if(membership.status==='ACTIVE'){<button type="button" (click)="makeActive(membership)" [disabled]="context.activeSocietyId()===membership.societyId">{{context.activeSocietyId()===membership.societyId?'Selected':'Use this society'}}</button>}</div></article>
          }
        }
        <a class="join-more" routerLink="/join">Join another society</a>
        <p class="error" role="alert" *ngIf="error()">{{ error() }}</p>
        <h2>Account actions</h2>
        <div class="actions"><a routerLink="/orders">My orders</a><a routerLink="/chef">Become a chef / Chef dashboard</a></div>
      </section>
    </main>
  `,
  styles: [`
    :host{display:block;min-height:100vh;background:var(--sc-page);color:var(--sc-ink)}.profile-page{max-width:920px;margin:auto;padding:26px}header{display:flex;align-items:center;justify-content:space-between;gap:18px;margin-bottom:36px}nav{display:flex;align-items:center;gap:18px}a{color:var(--sc-brand);text-decoration:none}.profile-card{background:var(--sc-surface);border:1px solid var(--sc-line);border-radius:20px;padding:30px}.eyebrow{color:var(--sc-brand);font-size:.75rem;text-transform:uppercase;letter-spacing:.1em;font-weight:700}.identity{display:flex;align-items:center;gap:18px;margin:24px 0 28px}.identity h1{margin:0}.identity p{margin:6px 0;color:var(--sc-muted)}.role{display:inline-block;padding:5px 9px;border-radius:99px;background:var(--sc-accent-soft);color:var(--sc-brand);font-size:.75rem;font-weight:700}.profile-card h2{margin-top:32px}article{display:flex;justify-content:space-between;align-items:center;gap:14px;border-top:1px solid #eee4dd;padding:16px 0}article small{display:block;margin-top:5px;color:var(--sc-muted)}.badge{background:var(--sc-success-bg);color:var(--sc-community);border-radius:99px;padding:7px 10px;font-size:.75rem}.actions{display:flex;gap:12px;flex-wrap:wrap}.actions a{border:1px solid var(--sc-line);border-radius:9px;padding:12px 15px;background:var(--sc-surface);font-weight:650}.error{color:var(--sc-danger)}.onboarding-note{padding:14px;border-radius:10px;background:var(--sc-success-bg);color:var(--sc-community)}@media(max-width:600px){.profile-page{padding:18px}.profile-card{padding:18px}header{align-items:flex-start;flex-direction:column;margin-bottom:24px}nav{width:100%;justify-content:space-between}.identity{align-items:flex-start}.identity h1{font-size:1.35rem}article{align-items:flex-start}}
  `],
})
export class ProfilePage {
  readonly auth = inject(AuthService);
  readonly context = inject(SocietyContextService);
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  readonly photoOnboarding = inject(ActivatedRoute).snapshot.queryParamMap.get('onboarding') === 'photo';
  readonly memberships = signal<Membership[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');

  constructor() {
    this.api.activeMemberships().subscribe({
      next: memberships => { this.memberships.set(memberships); this.loading.set(false); },
      error: () => { this.error.set('Membership details could not be loaded.'); this.loading.set(false); },
    });
  }

  roleLabel(): string {
    const role = this.auth.currentUser()?.role;
    return role === 'ADMIN' || role === 'MARKETPLACE_ADMIN' ? 'Administrator' : 'Resident';
  }

  continueAfterPhotoStep(): void {
    if (this.photoOnboarding) this.router.navigateByUrl('/dashboard');
  }

  /** Changes the resident's local browsing context after checking membership status in Identity's response. */
  makeActive(membership: Membership): void {
    const userId = this.auth.currentUser()?.id;
    if (userId && this.context.select(userId, membership.societyId, this.memberships())) {
      this.error.set('');
    } else this.error.set('Only an active society membership can be selected.');
  }
}
