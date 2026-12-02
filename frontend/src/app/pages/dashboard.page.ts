import { CommonModule } from '@angular/common';
import { Component, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService, FoodOrder, Listing, Membership } from '../services/api.service';
import { AuthService } from '../services/auth.service';
import { SocietyContextService } from '../services/society-context.service';
import { AccountMenuComponent } from '../components/account-menu.component';
import { BrandComponent } from '../components/brand.component';

const CATEGORY_SHORTCUTS = [
  { value: 'BREAKFAST', label: 'Breakfast', icon: '☀' },
  { value: 'THALI', label: 'Thali', icon: '◉' },
  { value: 'SNACKS', label: 'Snacks', icon: '✦' },
  { value: 'DESSERTS', label: 'Desserts', icon: '◇' },
];

@Component({
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, AccountMenuComponent, BrandComponent],
  template: `
    <main class="page resident-dashboard">
      <header class="dashboard-header"><app-brand [inverse]="true" /><nav aria-label="Main navigation"><a routerLink="/marketplace">Explore food</a><a routerLink="/orders">My orders</a><a routerLink="/assistant">Assistant</a><app-account-menu /></nav></header>
      <aside class="desktop-sidebar" aria-label="Community shortcuts">
        <p class="eyebrow">Your community</p>
        <a routerLink="/marketplace"><span aria-hidden="true">⌕</span> Explore food</a>
        <a routerLink="/orders"><span aria-hidden="true">▤</span> My orders</a>
        @if(chefAvailable()){<a routerLink="/chef/dashboard"><span aria-hidden="true">♨</span> Chef mode</a>}@else{<a routerLink="/chef"><span aria-hidden="true">♨</span> Become a chef</a>}
        <a routerLink="/assistant"><span aria-hidden="true">✧</span> AI assistant</a>
      </aside>
      @if (loading()) { <p class="notice" role="status">Loading your community…</p> }
      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
      @if (!loading() && memberships().length === 0) { <section class="panel"><h2>No active membership yet</h2><p>Join a society to explore its real home-chef menu.</p><a class="button" routerLink="/join">Find your society</a></section> }
      @if (memberships().length > 1) {
        <label class="society-select">Browse society
          <select [value]="selectedId()" (change)="chooseFromEvent($event)"><option value="">Choose an active society</option>
            @for (membership of memberships(); track membership.id) { <option [value]="membership.societyId">{{ membership.societyName }} · {{ membership.locality }}</option> }
          </select>
        </label>
      }
      @if (selected(); as membership) {
        <section class="society-ribbon"><span aria-hidden="true">⌖</span><div><small>Browsing in</small><strong>{{membership.societyName}}</strong><small>{{membership.locality}}, {{membership.city}} · Unit {{membership.unitNumber}}</small></div><a routerLink="/profile">Switch society</a></section>
        <section class="welcome-hero"><div><p class="eyebrow">Your society's home kitchen</p><h1>Homemade food,<br>close to home.</h1><p>Fresh menus shared by home chefs in {{membership.societyName}}.</p><a class="button" [routerLink]="['/marketplace']" [queryParams]="{societyId:membership.societyId}">Explore today's menu <span aria-hidden="true">→</span></a></div><div class="hero-stamp" aria-hidden="true"><span>⌂</span><small>MADE AT HOME<br>SHARED NEARBY</small></div></section>

        <section class="community-shortcuts" aria-label="Community shortcuts">
          <a class="shortcut explore" [routerLink]="['/marketplace']" [queryParams]="{societyId:membership.societyId}"><span aria-hidden="true">⌕</span><strong>Explore Food</strong><small>See today's menu</small></a>
          <a class="shortcut orders-shortcut" routerLink="/orders"><span aria-hidden="true">▤</span><strong>My Orders</strong><small>Pickup and history</small></a>
          @if(chefAvailable()){<a class="shortcut chef-shortcut" routerLink="/chef/dashboard"><span aria-hidden="true">♨</span><strong>Chef Mode</strong><small>Manage your kitchen</small></a>}@else{<a class="shortcut chef-shortcut" routerLink="/chef"><span aria-hidden="true">♨</span><strong>Become a Chef</strong><small>Share your cooking</small></a>}
          <a class="shortcut ai-shortcut" routerLink="/assistant"><span aria-hidden="true">✧</span><strong>AI Assistant</strong><small>Find something to eat</small></a>
        </section>

        <section class="food-section" aria-labelledby="food-heading">
          <div class="section-title"><div><p class="eyebrow">Made in your neighbourhood</p><h2 id="food-heading">What's cooking nearby?</h2></div><a routerLink="/marketplace" [queryParams]="{societyId:membership.societyId}">View all meals →</a></div>
          <div class="food-search"><span aria-hidden="true">⌕</span><input aria-label="Search society food" [(ngModel)]="query" placeholder="Search dishes, ingredients or cuisine" /><select aria-label="Filter dietary type" [(ngModel)]="dietFilter"><option value="">Any dietary type</option><option value="VEGETARIAN">Vegetarian</option><option value="NON_VEGETARIAN">Non-vegetarian</option></select></div>
          <nav class="category-shortcuts" aria-label="Food categories">@for(category of categories;track category.value){<button type="button" [class.active]="activeCategory()===category.value" (click)="setCategory(category.value)"><span aria-hidden="true">{{category.icon}}</span>{{category.label}}</button>}<button type="button" [class.active]="activeCategory()===''" (click)="setCategory('')">All meals</button></nav>
          @if (listingsLoading()) { <div class="meal-grid"><article class="meal-skeleton" aria-label="Loading menu"></article><article class="meal-skeleton" aria-label="Loading menu"></article><article class="meal-skeleton" aria-label="Loading menu"></article></div> }
          @else if (visibleListings().length === 0) { <div class="empty-menu"><span aria-hidden="true">⌂</span><h3>{{listings().length ? 'No dishes match those filters' : 'No menus published yet'}}</h3><p>{{listings().length ? 'Try another category or search term.' : 'Home chefs in this society have not published an active menu yet.'}}</p>@if(listings().length){<button type="button" (click)="clearFilters()">Clear filters</button>}</div> }
          @else { <div class="meal-grid">@for (listing of visibleListings().slice(0,6); track listing.id) {
            <article class="meal-card"><a class="meal-photo" [routerLink]="['/marketplace']" [queryParams]="{societyId:membership.societyId}" [attr.aria-label]="'Explore '+listing.title">
              @if(listing.photoUrl){<img [src]="listing.photoUrl" [alt]="listing.title" loading="lazy"/>}@else{<span class="photo-placeholder" aria-label="Chef has not added a photo">⌂</span>}
            </a><div class="meal-details"><div class="meal-meta"><span>{{foodLabel(listing)}}</span>@if(listing.foodType==='VEGETARIAN'){<span class="veg" aria-label="Vegetarian">● Veg</span>}@else if(listing.foodType==='NON_VEGETARIAN'){<span class="nonveg">● Non-veg</span>}</div><h3>{{listing.title}}</h3><p>{{listing.description}}</p><div class="chef-line"><span>By {{listing.chefName}}</span><span>{{listing.availableQuantity}} portions</span></div><div class="meal-price"><strong>{{listing.pricePaise/100|currency:'INR'}}</strong><a [routerLink]="['/marketplace']" [queryParams]="{societyId:membership.societyId}">View meal</a></div></div></article>
          }</div> }
        </section>
      } @else if (!loading() && memberships().length > 1) { <section class="empty-menu"><h2>Choose a society to see its menu</h2><p>Your food discovery stays within societies where you have an active membership.</p></section> }

      <section class="orders-preview"><div class="section-title"><div><p class="eyebrow">Your pickup plans</p><h2>Recent orders</h2></div><a routerLink="/orders">Order history →</a></div>
        @if (ordersLoading()) { <p class="notice" role="status">Loading order history…</p> }
        @else if (orders().length === 0) { <p class="empty-menu compact">Your orders will appear here after you place one.</p> }
        @else { @for (order of orders().slice(0,3); track order.id) { <article class="order-row"><div><strong>{{order.title}}</strong><small>{{order.createdAt|date:'medium'}} · {{order.quantity}} portion(s)</small></div><span class="status">{{statusLabel(order.status)}}</span></article> } }
      </section>
      <nav class="mobile-bottom-nav" aria-label="Quick navigation">
        <a routerLink="/marketplace"><span aria-hidden="true">⌕</span>Explore</a>
        <a routerLink="/orders"><span aria-hidden="true">▤</span>Orders</a>
        @if(chefAvailable()){<a routerLink="/chef/dashboard"><span aria-hidden="true">♨</span>Chef</a>}@else{<a routerLink="/chef"><span aria-hidden="true">♨</span>Chef</a>}
        <a routerLink="/assistant"><span aria-hidden="true">✧</span>Assistant</a>
      </nav>
    </main>
  `,
  styles: [],
})
/** Builds a community dashboard from memberships, active listings and real order history. */
export class DashboardPage {
  private readonly api = inject(ApiService);
  private readonly auth = inject(AuthService);
  private readonly context = inject(SocietyContextService);
  readonly categories = CATEGORY_SHORTCUTS;
  readonly memberships = signal<Membership[]>([]);
  readonly selectedId = signal('');
  readonly listings = signal<Listing[]>([]);
  readonly orders = signal<FoodOrder[]>([]);
  readonly loading = signal(true);
  readonly listingsLoading = signal(false);
  readonly ordersLoading = signal(true);
  readonly chefAvailable = signal(false);
  readonly error = signal('');
  readonly activeCategory = signal('');
  query = '';
  dietFilter = '';
  private requestGeneration = 0;
  private readonly contextReady = signal(false);

  constructor() {
    effect(() => {
      const contextId = this.context.activeSocietyId(); this.context.revision();
      if (!this.contextReady() || contextId === this.selectedId()) return;
      this.applySociety(contextId);
    });
    this.api.activeMemberships().subscribe({
      next: memberships => {
        const active = memberships.filter(item => item.status === 'ACTIVE');
        this.memberships.set(active);
        const userId = this.auth.currentUser()?.id;
        const selected = userId ? this.context.initialize(userId, active) : '';
        this.loading.set(false);
        this.contextReady.set(true);
        if (selected) this.choose(selected);
      },
      error: () => { this.error.set('Society memberships could not be loaded.'); this.loading.set(false); },
    });
    this.api.myOrders().subscribe({ next: orders => { this.orders.set(orders); this.ordersLoading.set(false); }, error: () => this.ordersLoading.set(false) });
    this.api.chef().subscribe({ next: () => this.chefAvailable.set(true), error: () => this.chefAvailable.set(false) });
  }

  selected(): Membership | undefined { return this.memberships().find(item => item.societyId === this.selectedId()); }

  /** Converts a typed select event and accepts only an active membership returned by Identity. */
  chooseFromEvent(event: Event): void {
    if (event.target instanceof HTMLSelectElement) this.choose(event.target.value);
  }

  choose(id: string): void {
    if (!id) { this.requestGeneration++; this.applySociety(''); return; }
    const userId = this.auth.currentUser()?.id;
    if (!userId || !this.context.select(userId, id, this.memberships())) return;
    this.applySociety(id);
  }

  /** Clears cached menu content before the active society request is issued. */
  private applySociety(id: string): void {
    this.selectedId.set(id);
    this.activeCategory.set(''); this.query = ''; this.dietFilter = '';
    this.listings.set([]);
    if (!id) return;
    const generation = ++this.requestGeneration;
    this.listingsLoading.set(true);
    this.api.discover(id).subscribe({
      next: listings => {
        if (generation !== this.requestGeneration || this.selectedId() !== id) return;
        this.listings.set(listings); this.listingsLoading.set(false);
      },
      error: () => {
        if (generation !== this.requestGeneration || this.selectedId() !== id) return;
        this.error.set('Marketplace listings could not be loaded.'); this.listingsLoading.set(false);
      },
    });
  }

  setCategory(category: string): void { this.activeCategory.set(category); }
  clearFilters(): void { this.query = ''; this.dietFilter = ''; this.activeCategory.set(''); }

  /** Filters only the server-returned society menu; the backend remains responsible for access and stock. */
  visibleListings(): Listing[] {
    const query = this.query.trim().toLocaleLowerCase();
    return this.listings().filter(listing =>
      (!this.activeCategory() || listing.foodCategory === this.activeCategory())
      && (!this.dietFilter || listing.foodType === this.dietFilter)
      && (!query || `${listing.title} ${listing.description} ${listing.cuisine || ''} ${listing.ingredients || ''} ${listing.chefName}`.toLocaleLowerCase().includes(query))
    );
  }

  foodLabel(listing: Listing): string { return listing.cuisine || (listing.foodCategory || 'HOME COOKED').replaceAll('_', ' '); }
  statusLabel(status: string): string { return status.replaceAll('_', ' ').toLowerCase(); }
}
