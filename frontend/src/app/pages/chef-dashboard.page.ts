import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService, Chef, FoodOrder, Listing, OrderStatus } from '../services/api.service';
import { AccountMenuComponent } from '../components/account-menu.component';
import { BrandComponent } from '../components/brand.component';
import { ImagePickerComponent } from '../components/image-picker.component';
import { FormsModule } from '@angular/forms';

@Component({
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, AccountMenuComponent, BrandComponent, ImagePickerComponent],
  template: `
    <main class="page"><header><app-brand link="/dashboard" /><nav><a routerLink="/chef/listings">My listings</a><a routerLink="/chef/orders">Incoming orders</a><a routerLink="/chef/earnings">Earnings</a><app-account-menu /></nav></header>
      @if (loading()) { <p class="notice">Loading chef dashboard…</p> }
      @else if (error()) { <p class="error" role="alert">{{ error() }}</p> }
      @else if (chef(); as profile) {
        <p class="eyebrow">Chef dashboard · {{ societyName() }}</p><h1>Welcome, {{ profile.displayName }}</h1><p class="lead">{{ profile.bio }}</p>
        <section class="chef-photo"><app-image-picker label="Kitchen photo" alt="Chef kitchen photo" fallback="Your kitchen" [existingUrl]="profile.profilePhotoUrl" (selectedChange)="selectPhoto($event)" />
          <div><button type="button" [disabled]="photoSaving() || !photoFile()" (click)="savePhoto()">{{photoSaving()?'Saving…':'Save photo'}}</button>
          @if(profile.profilePhotoUrl){<button type="button" class="secondary" [disabled]="photoSaving()" (click)="removePhoto()">Remove photo</button>}</div>
          @if(photoError()){<p class="error" role="alert">{{photoError()}}</p>}</section>
        <div class="stats"><article><span>{{ activeListings() }}</span><small>Active listings</small></article><article><span>{{ portions() }}</span><small>Available portions</small></article><article><span>{{ count('PLACED') }}</span><small>New orders</small></article><article><span>{{ count('PREPARING') }}</span><small>Being prepared</small></article><article><span>{{ count('READY_FOR_PICKUP') }}</span><small>Ready for pickup</small></article><article><span>{{ count('FULFILLED') }}</span><small>Completed</small></article></div>
        <section class="panel"><div class="section-title"><h2>My listings</h2><a class="button" routerLink="/chef/listings">Manage listings</a></div>
          @if (listings().length === 0) { <p class="empty">You have not created a listing yet.</p> }
          @else { @for (listing of listings().slice(0, 4); track listing.id) { <article class="row"><div><strong>{{ listing.title }}</strong><small>{{ listing.pricePaise / 100 | currency:'INR' }} · {{ listing.availableQuantity }} available · {{ listing.status }}</small></div></article> } }
        </section>
        <section class="panel"><div class="section-title"><h2>Incoming orders</h2><a routerLink="/chef/orders">Manage orders →</a></div>
          @if (orders().length === 0) { <p class="empty">New pickup requests will appear here.</p> }
          @else { @for (order of activeOrders().slice(0, 4); track order.id) { <article class="row"><div><strong>{{ order.title }} × {{ order.quantity }}</strong><small>{{ label(order.status) }} · {{ order.createdAt | date:'short' }} · Pickup for {{ order.residentUnitNumber || 'resident' }}</small></div></article> } }
        </section>
      }
    </main>
  `,
  styles: [`
    :host{display:block;min-height:100vh;background:var(--sc-page);color:var(--sc-ink)}.page{width:min(1480px,calc(100% - 48px));max-width:none;padding:clamp(20px,3vw,40px);margin:auto}header,.section-title,.row{display:flex;align-items:center;justify-content:space-between;gap:16px}header{padding:10px 0 34px;border-bottom:1px solid var(--sc-line)}.brand{font-weight:800;font-size:1.2rem;color:var(--sc-brand)}nav{display:flex;gap:18px;flex-wrap:wrap}a{color:var(--sc-brand);text-decoration:none}.eyebrow{color:var(--sc-brand);text-transform:uppercase;letter-spacing:.1em;font-size:.75rem;font-weight:700}h1{font-size:clamp(2rem,5vw,3.8rem);margin:.3em 0}.lead{color:var(--sc-muted)}.stats{display:grid;grid-template-columns:repeat(auto-fit,minmax(160px,1fr));gap:12px;margin:26px 0}.stats article,.panel{background:var(--sc-surface);border:1px solid var(--sc-line);border-radius:16px;padding:20px}.stats span{display:block;font-size:1.7rem;font-weight:800;color:var(--sc-brand)}.stats small,.row small{display:block;color:var(--sc-muted);margin-top:5px}.panel{margin:16px 0}.button{background:var(--sc-brand);color:white;padding:11px 14px;border-radius:9px}.row{border-top:1px solid var(--sc-line);padding:13px 0}.empty,.notice{padding:13px;background:var(--sc-surface-soft);border-radius:9px}.error{color:var(--sc-danger)}.chef-photo{display:flex;align-items:center;gap:16px;flex-wrap:wrap;padding:18px;background:var(--sc-surface);border:1px solid var(--sc-line);border-radius:16px}.chef-photo>div{display:flex;gap:8px;flex-wrap:wrap}.chef-photo button{padding:11px 14px;border:0;border-radius:9px;background:var(--sc-brand);color:#fff;cursor:pointer}.chef-photo button.secondary{background:transparent;color:var(--sc-brand);border:1px solid var(--sc-line)}@media(max-width:650px){.page{width:calc(100% - 28px);padding:18px 0}header{align-items:flex-start;flex-direction:column}nav{gap:12px}.section-title,.row{align-items:flex-start;flex-direction:column}}
  `],
})
export class ChefDashboardPage {
  private readonly api = inject(ApiService);
  readonly chef = signal<Chef | null>(null);
  readonly listings = signal<Listing[]>([]);
  readonly orders = signal<FoodOrder[]>([]);
  readonly societyName = signal('');
  readonly loading = signal(true);
  readonly error = signal('');
  readonly photoSaving = signal(false);
  readonly photoError = signal('');
  readonly photoFile = signal<File | null>(null);

  constructor() {
    let remaining = 3;
    const done = () => { remaining -= 1; if (remaining === 0) this.loading.set(false); };
    this.api.chef().subscribe({
      next: chef => {
        this.chef.set(chef);
        done();
        this.api.activeMemberships().subscribe({
          next: memberships => {
            const selected = memberships.find(item => item.societyId === chef.societyId);
            this.societyName.set(selected?.societyName || 'Your society');
          },
          error: () => this.societyName.set('Your society'),
        });
      },
      error: () => { this.error.set('Chef profile could not be loaded.'); done(); },
    });
    this.api.myListings().subscribe({
      next: listings => { this.listings.set(listings); done(); },
      error: () => { this.error.set('Your listings could not be loaded.'); done(); },
    });
    this.api.receivedOrders().subscribe({
      next: orders => { this.orders.set(orders); done(); },
      error: () => { this.error.set('Incoming orders could not be loaded.'); done(); },
    });
  }

  activeListings(): number { return this.listings().filter(listing => listing.status === 'ACTIVE').length; }
  portions(): number { return this.listings().filter(listing => listing.status === 'ACTIVE').reduce((sum, listing) => sum + listing.availableQuantity, 0); }
  count(status: OrderStatus): number { return this.orders().filter(order => order.status === status).length; }
  activeOrders(): FoodOrder[] { return this.orders().filter(order => !['FULFILLED', 'CANCELLED'].includes(order.status)); }
  label(status: string): string { return status.replaceAll('_', ' ').toLowerCase(); }

  /** Uploads an optional kitchen photo through the authenticated Marketplace API. */
  selectPhoto(file: File | null): void { this.photoFile.set(file); this.photoError.set(''); }
  savePhoto(): void {
    const file = this.photoFile(); if (!file || this.photoSaving()) return;
    this.photoSaving.set(true); this.photoError.set('');
    this.api.uploadChefPhoto(file).subscribe({
      next: () => this.api.chef().subscribe({ next: chef => { this.chef.set(chef); this.photoFile.set(null); this.photoSaving.set(false); }, error: () => this.photoSaving.set(false) }),
      error: () => { this.photoError.set('Kitchen photo could not be saved. Check the file and retry.'); this.photoSaving.set(false); },
    });
  }
  removePhoto(): void {
    if (this.photoSaving()) return;
    this.photoSaving.set(true); this.photoError.set('');
    this.api.removeChefPhoto().subscribe({ next: () => this.api.chef().subscribe({ next: chef => { this.chef.set(chef); this.photoSaving.set(false); }, error: () => this.photoSaving.set(false) }), error: () => { this.photoError.set('Kitchen photo could not be removed.'); this.photoSaving.set(false); } });
  }
}
