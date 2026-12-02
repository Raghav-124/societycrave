import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService, FoodOrder, OrderStatus } from '../services/api.service';
import { AccountMenuComponent } from '../components/account-menu.component';
import { BrandComponent } from '../components/brand.component';

@Component({
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, AccountMenuComponent, BrandComponent],
  template: `
    <main class="page"><header><app-brand link="/chef/dashboard" suffix="Chef" /><nav><a routerLink="/chef/listings">My listings</a><app-account-menu /></nav></header>
      <p class="eyebrow">Chef workspace</p><h1>Incoming orders</h1><p class="lead">Manage pickup requests and keep residents updated.</p>
      @if (loading() && orders().length === 0) { <p class="notice">Loading orders…</p> }
      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
      @if (!loading() || orders().length > 0) {
        <h2>Active orders</h2>
        @if (activeOrders().length === 0) { <section class="empty"><p>No active pickup requests.</p></section> }
        @for (order of activeOrders(); track order.id) {
          <article class="order"><div class="order-head"><div><p class="eyebrow">{{ order.createdAt | date:'medium' }}</p><h2>{{ order.title }} <small>× {{ order.quantity }}</small></h2><p>Resident unit: <strong>{{ order.residentUnitNumber || 'Not available' }}</strong></p></div><span class="status">{{ label(order.status) }}</span></div>
            <p><strong>Payment:</strong> {{ paymentLabel(order) }}</p><p><strong>Pickup instructions:</strong> {{ order.pickupInstructions || 'Add or share pickup instructions with the resident.' }}</p>
            <div class="actions">@if (next(order.status); as nextStatus) { <button (click)="transition(order, nextStatus)" [disabled]="updating() === order.id">Mark {{ label(nextStatus) }}</button> }
              @if(order.status==='READY_FOR_PICKUP' && order.paymentMethod==='CASH_ON_PICKUP' && order.paymentStatus!=='COLLECTED'){<button (click)="collectCash(order)" [disabled]="updating()===order.id">Confirm cash collected</button>}
              @if(order.status==='READY_FOR_PICKUP' && (order.paymentStatus==='PAID'||order.paymentStatus==='COLLECTED')){<form class="verify-form" (ngSubmit)="verifyPickup(order)"><label [for]="'pickup-'+order.id">Resident pickup code</label><input [id]="'pickup-'+order.id" [name]="'code-'+order.id" [(ngModel)]="pickupInputs[order.id]" inputmode="numeric" pattern="[0-9]{6}" minlength="6" maxlength="6" required placeholder="6-digit code"><button type="submit" [disabled]="updating()===order.id || !pickupInputs[order.id]">Verify & complete pickup</button></form>}
              <a [routerLink]="['/inbox']" [queryParams]="{orderId:order.id}">Message resident</a>
              @if (canCancel(order.status)) { <button class="cancel" (click)="cancel(order)" [disabled]="updating() === order.id">Cancel order</button> }
            </div>
          </article>
        }
        <h2>Order history</h2>
        @if (history().length === 0) { <section class="empty"><p>Fulfilled and cancelled orders will appear here.</p></section> }
        @for (order of history(); track order.id) {
          <article class="order"><div class="order-head"><div><p class="eyebrow">{{ order.createdAt | date:'medium' }}</p><h2>{{ order.title }} <small>× {{ order.quantity }}</small></h2><p>Resident unit: <strong>{{ order.residentUnitNumber || 'Not available' }}</strong></p></div><span class="status">{{ label(order.status) }}</span></div>
            <p><strong>Payment:</strong> {{ paymentLabel(order) }}</p><p><strong>Pickup instructions:</strong> {{ order.pickupInstructions || 'No pickup instructions were saved.' }}</p>
          </article>
        }
      }
    </main>
  `,
  styles: [`
    :host{display:block;min-height:100vh;background:var(--sc-page);color:var(--sc-ink)}.page{width:min(1480px,calc(100% - 48px));max-width:none;margin:auto;padding:26px}header,.order-head{display:flex;justify-content:space-between;align-items:center;gap:14px}header{margin-bottom:48px}.brand{font-weight:800;color:var(--sc-brand)}nav{display:flex;gap:18px}a{color:var(--sc-brand);text-decoration:none}.eyebrow{color:var(--sc-brand);font-size:.75rem;font-weight:700;letter-spacing:.1em;text-transform:uppercase}h1{font-size:3rem;margin:.2em 0}.lead,.order p{color:var(--sc-muted)}.order,.empty{background:var(--sc-surface);border:1px solid var(--sc-line);border-radius:16px;padding:22px;margin:16px 0}.order-head h2{margin:0}.order-head h2 small{font-size:.9rem}.status{background:var(--sc-accent-soft);color:var(--sc-brand);border-radius:30px;padding:8px 11px;font-size:.78rem;white-space:nowrap}.actions{display:flex;gap:9px;align-items:center;flex-wrap:wrap}.actions button{background:var(--sc-brand);color:white;border:0;border-radius:8px;padding:10px 13px;font-weight:700;cursor:pointer}.actions .cancel{background:transparent;border:1px solid #a62325;color:var(--sc-danger)}.actions button:disabled{opacity:.55}.verify-form{display:flex;align-items:center;gap:7px;flex-wrap:wrap}.verify-form input{width:110px;padding:9px;border:1px solid var(--sc-line);border-radius:7px;font:inherit}.notice,.error{background:var(--sc-surface);padding:14px;border-radius:9px}.error{color:var(--sc-danger)}@media(max-width:600px){.order-head{align-items:flex-start;flex-direction:column}h1{font-size:2.4rem}}
  `],
})
/** Presents chef order transitions; payment collection and fulfilment remain validated by Marketplace. */
export class ChefOrdersPage {
  private readonly api = inject(ApiService);
  readonly orders = signal<FoodOrder[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly updating = signal('');
  pickupInputs:Record<string,string>={};

  constructor() { this.load(); }

  load(): void {
    this.api.receivedOrders().subscribe({
      next: orders => { this.orders.set(orders); this.loading.set(false); },
      error: () => { this.error.set('Orders could not be loaded.'); this.loading.set(false); },
    });
  }

  sorted(): FoodOrder[] {
    const priority: Record<OrderStatus, number> = { PLACED: 0, ACCEPTED: 1, PREPARING: 2, READY_FOR_PICKUP: 3, FULFILLED: 4, CANCELLED: 5 };
    return [...this.orders()].sort((a, b) => priority[a.status] - priority[b.status] || a.createdAt.localeCompare(b.createdAt));
  }

  activeOrders(): FoodOrder[] {
    return this.sorted().filter(order => !['FULFILLED', 'CANCELLED'].includes(order.status));
  }

  history(): FoodOrder[] {
    return this.sorted().filter(order => ['FULFILLED', 'CANCELLED'].includes(order.status));
  }

  next(status: OrderStatus): OrderStatus | null {
    const next: Partial<Record<OrderStatus, OrderStatus>> = { PLACED: 'ACCEPTED', ACCEPTED: 'PREPARING', PREPARING: 'READY_FOR_PICKUP' };
    return next[status] || null;
  }

  canCancel(status: OrderStatus): boolean { return ['PLACED', 'ACCEPTED', 'PREPARING', 'READY_FOR_PICKUP'].includes(status); }
  label(status: string): string { return status.replaceAll('_', ' ').toLowerCase(); }

  paymentLabel(order: FoodOrder): string {
    if (order.paymentMethod === 'RAZORPAY') return order.paymentStatus === 'PAID' ? 'Razorpay · paid' : `Razorpay · ${this.label(order.paymentStatus || 'PENDING')}`;
    if (order.status === 'CANCELLED' && order.paymentStatus !== 'COLLECTED') return 'Cash order cancelled · no cash collected';
    return order.paymentStatus === 'COLLECTED' ? 'Cash collected' : 'Cash due at pickup';
  }

  transition(order: FoodOrder, status: OrderStatus): void {
    this.updating.set(order.id);
    this.error.set('');
    this.api.updateOrderStatus(order.id, status).subscribe({
      next: () => { this.updating.set(''); this.load(); },
      error: response => {
        this.updating.set('');
        this.error.set(response.status === 409 ? 'That order changed before the update completed. Refreshing order status.' : 'The order status could not be updated.');
        this.load();
      },
    });
  }

  cancel(order: FoodOrder): void {
    const reason = window.prompt('Why does this order need to be cancelled?');
    if (!reason?.trim()) return;
    if (!window.confirm('Cancel this order and request a refund when the payment was captured?')) return;
    this.updating.set(order.id);
    this.error.set('');
    this.api.cancelOrderByChef(order.id, reason.trim()).subscribe({
      next: () => { this.updating.set(''); this.load(); },
      error: response => {
        this.updating.set('');
        this.error.set(response.status === 409 ? 'The order can no longer be cancelled or its payment needs reconciliation.' : 'The cancellation could not be completed.');
        this.load();
      },
    });
  }

  collectCash(order:FoodOrder):void{if(!window.confirm('Confirm that you received the cash for this order?'))return;this.updating.set(order.id);this.api.collectCash(order.id).subscribe({next:()=>{this.updating.set('');this.load();},error:()=>{this.updating.set('');this.error.set('Cash collection could not be confirmed.');}});}
  verifyPickup(order:FoodOrder):void{const code=this.pickupInputs[order.id]?.trim();if(!/^[0-9]{6}$/.test(code||'')||this.updating())return;this.updating.set(order.id);this.error.set('');this.api.verifyPickup(order.id,code).subscribe({next:()=>{this.pickupInputs[order.id]='';this.updating.set('');this.load();},error:response=>{this.updating.set('');if(response.status===400)this.pickupInputs[order.id]='';this.error.set(response.status===400?'The pickup code did not match. Check the resident’s current code and retry.':response.status===409?'Pickup cannot be verified yet. Confirm the order is ready and payment or cash collection is complete.':'Pickup verification failed. The order list has been refreshed.');this.load();}});}
}
