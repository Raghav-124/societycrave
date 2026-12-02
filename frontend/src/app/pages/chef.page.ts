import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ApiService, Membership } from '../services/api.service';
import { AccountMenuComponent } from '../components/account-menu.component';
import { BrandComponent } from '../components/brand.component';
import { ImagePickerComponent } from '../components/image-picker.component';

@Component({
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, AccountMenuComponent, BrandComponent, ImagePickerComponent],
  template: `
    <main class="page"><header><app-brand link="/dashboard" /><app-account-menu /></header>
      @if (checking()) { <p class="notice">Checking your chef profile and society membership…</p> }
      @else {
        <section><p class="eyebrow">Chef onboarding</p><h1>Share your kitchen with your society.</h1><p class="lead">Introduce your cooking and the pickup details neighbours need.</p>
          @if (memberships().length === 0) { <div class="notice"><strong>An active society membership is required.</strong><p>Join a society before creating a chef profile.</p><a routerLink="/join">Find a society →</a></div> }
          @else {
            <form (ngSubmit)="submit()" #form="ngForm">
              <label>Active society
                @if (memberships().length === 1) { <span class="society">{{ memberships()[0].societyName }} · {{ memberships()[0].locality }}</span> }
                @else { <select name="societyId" [(ngModel)]="societyId" required><option value="">Select the society for your kitchen</option>@for (membership of memberships(); track membership.id) { <option [value]="membership.societyId">{{ membership.societyName }} · {{ membership.locality }}</option> }</select> }
              </label>
              <label>Chef display name<input name="displayName" [(ngModel)]="displayName" required maxlength="255" autocomplete="name"></label>
              <app-image-picker label="Kitchen photo (optional)" alt="Kitchen photo preview" fallback="Your kitchen" (selectedChange)="selectKitchenPhoto($event)" />
              <label>About your cooking<textarea name="bio" [(ngModel)]="bio" required maxlength="2000" rows="4"></textarea></label>
              <div class="grid"><label>Cuisine specialties<input name="cuisineSpecialties" [(ngModel)]="cuisineSpecialties" required maxlength="1000" placeholder="North Indian, Bengali"></label><label>Food categories<input name="foodCategories" [(ngModel)]="foodCategories" required maxlength="1000" placeholder="Thali, Snacks, Desserts"></label></div>
              <label>Pickup instructions<textarea name="pickupInstructions" [(ngModel)]="pickupInstructions" required maxlength="1000" rows="3" placeholder="Share safe, practical pickup directions"></textarea></label>
              @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
              <button type="submit" [disabled]="saving() || form.invalid || memberships().length === 0">{{ saving() ? 'Creating profile…' : 'Create chef profile' }}</button>
              @if (created()) { <a routerLink="/chef/dashboard">Continue to chef dashboard</a> }
            </form>
          }
        </section>
      }
    </main>
  `,
  styles: [`
    :host{display:block;min-height:100vh;background:var(--sc-page);color:var(--sc-ink)}.page{width:min(1480px,calc(100% - 48px));max-width:none;margin:auto;padding:26px}header{display:flex;justify-content:space-between;margin-bottom:50px}.brand{font-weight:800;font-size:1.2rem;color:var(--sc-brand)}a{color:var(--sc-brand);text-decoration:none}section{background:var(--sc-surface);border:1px solid var(--sc-line);border-radius:20px;padding:32px}.eyebrow{color:var(--sc-brand);font-size:.75rem;font-weight:700;letter-spacing:.1em;text-transform:uppercase}h1{font-size:clamp(2rem,5vw,3.8rem);margin:.3em 0}.lead{color:var(--sc-muted)}form{display:grid;gap:17px;margin-top:30px}label{display:grid;gap:7px;font-weight:700}.grid{display:grid;grid-template-columns:1fr 1fr;gap:14px}input,textarea,select{width:100%;box-sizing:border-box;padding:13px;border:1px solid var(--sc-line);border-radius:9px;font:inherit}.society{padding:13px;border-radius:9px;background:var(--sc-surface-soft)}.notice{background:var(--sc-surface-soft);padding:18px;border-radius:12px}.error{color:var(--sc-danger)}form>button{background:var(--sc-brand);color:white;border:0;border-radius:9px;padding:14px;font-weight:700;cursor:pointer}form>button:disabled{opacity:.55}@media(max-width:600px){section{padding:22px}.grid{grid-template-columns:1fr}}
  `],
})
/** Creates a chef profile only for a society where the signed-in resident has active membership. */
export class ChefPage {
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  readonly memberships = signal<Membership[]>([]);
  readonly checking = signal(true);
  readonly saving = signal(false);
  readonly error = signal('');
  readonly created = signal(false);
  societyId = '';
  displayName = '';
  private kitchenPhoto: File | null = null;
  bio = '';
  cuisineSpecialties = '';
  foodCategories = '';
  pickupInstructions = '';

  constructor() {
    let remaining = 2;
    const finish = () => { remaining -= 1; if (remaining === 0) this.checking.set(false); };
    this.api.activeMemberships().subscribe({
      next: items => {
        const active = items.filter(item => item.status === 'ACTIVE');
        this.memberships.set(active);
        if (active.length === 1) this.societyId = active[0].societyId;
        finish();
      },
      error: () => { this.error.set('Active society memberships could not be loaded.'); finish(); },
    });
    this.api.chef().subscribe({
      next: () => this.router.navigateByUrl('/chef/dashboard'),
      error: response => {
        if (response.status !== 404) this.error.set('Chef profile status could not be checked.');
        finish();
      },
    });
  }

  submit(): void {
    if (!this.societyId) {
      this.error.set('Select an active society for your chef profile.');
      return;
    }
    this.saving.set(true);
    this.error.set('');
    this.api.createChef({
      societyId: this.societyId,
      displayName: this.displayName.trim(),
      profilePhotoUrl: null,
      bio: this.bio.trim(),
      cuisineSpecialties: this.cuisineSpecialties.trim(),
      foodCategories: this.foodCategories.trim(),
      pickupInstructions: this.pickupInstructions.trim(),
    }).subscribe({
      next: () => {
        if (!this.kitchenPhoto) { this.saving.set(false); this.router.navigateByUrl('/chef/dashboard'); return; }
        this.api.uploadChefPhoto(this.kitchenPhoto).subscribe({
          next: () => { this.saving.set(false); this.router.navigateByUrl('/chef/dashboard'); },
          error: () => {
            this.saving.set(false); this.created.set(true);
            this.error.set('Chef profile was created, but the optional photo was not saved. You can upload it from the chef dashboard.');
          },
        });
      },
      error: response => {
        this.saving.set(false);
        if (response.status === 409) {
          this.router.navigateByUrl('/chef/dashboard');
          return;
        }
        this.error.set(response.status === 403
          ? 'You need an active membership in the selected society.'
          : 'Chef profile could not be created. Check your details and retry.');
      },
    });
  }

  /** Keeps photo optional; the chef record is saved first so the upload is tied to its owner. */
  selectKitchenPhoto(file: File | null): void { this.kitchenPhoto = file; }
}
