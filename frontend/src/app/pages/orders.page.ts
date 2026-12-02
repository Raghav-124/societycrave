import { CommonModule } from '@angular/common';
import { Component, DestroyRef, effect, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { ApiService, CancellationPreview, FoodOrder, RefundRecord } from '../services/api.service';
import { AccountMenuComponent } from '../components/account-menu.component';
import { BrandComponent } from '../components/brand.component';
import { RazorpayCheckoutService } from '../services/razorpay-checkout.service';
import { AuthService } from '../services/auth.service';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, Subscription, catchError, exhaustMap, finalize, interval, timeout } from 'rxjs';

@Component({
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, AccountMenuComponent, BrandComponent],
  template: `
    <main class="page"><header><app-brand link="/dashboard" /><nav><a routerLink="/marketplace">Marketplace</a><app-account-menu /></nav></header>
      <p class="eyebrow">Pickup requests</p><h1>My orders</h1><p class="lead">Your order history and the current pickup status.</p>
      @if (loading()) { <p class="notice">Loading your orders…</p> }
      @else if (error()) { <p class="error" role="alert">{{ error() }}</p> }
      @else if (orders().length === 0) { <section class="empty"><h2>No orders yet</h2><p>Browse your society’s menu to request a pickup meal.</p><a routerLink="/marketplace">Browse marketplace →</a></section> }
      @else { @for (order of orders(); track order.id) {
        <article class="order"><div class="order-head"><div><p class="eyebrow">{{ order.createdAt | date:'medium' }}</p><h2>{{ order.title }}</h2><p>Prepared by {{ order.chefName }}</p></div><span class="status">{{ label(order.status) }}</span></div>
          <div class="details"><span>Quantity: {{ order.quantity }}</span><span>Unit price: {{ order.unitPricePaise / 100 | currency:'INR' }}</span><strong>Total: {{ order.unitPricePaise * order.quantity / 100 | currency:'INR' }}</strong></div>
          @if(order.status !== 'CANCELLED') {
            <section class="tracker" aria-label="Order preparation progress">
              <div class="segments" role="progressbar" [attr.aria-valuemin]="0" [attr.aria-valuemax]="4" [attr.aria-valuenow]="stageIndex(order.status)">
                @for(stage of stages;track stage.status;let i=$index){<span class="segment" [class.done]="stageIndex(order.status)>i" [class.current]="stageIndex(order.status)===i" [class.future]="stageIndex(order.status)<i"></span>}
              </div>
              <ol class="stage-list">@for(stage of stages;track stage.status;let i=$index){<li [class.done]="stageIndex(order.status)>i" [class.current]="stageIndex(order.status)===i"><span class="stage-icon" aria-hidden="true">{{stage.icon}}</span><strong>{{stage.label}}</strong>@if(stageTime(order,stage.status)){<time>{{stageTime(order,stage.status)! | date:'shortTime'}}</time>}</li>}</ol>
              <p class="stage-message" aria-live="polite">{{stageMessage(order.status)}}</p>
              @if((order.status==='ACCEPTED'||order.status==='PREPARING') && order.acceptedAt){<p class="free-window">Free cancellation ends {{freeCancellationDeadline(order) | date:'shortTime'}} · {{freeWindowRemaining(order)}} remaining.</p>}
            </section>
          } @else { <p class="cancelled-state">This order was cancelled{{order.cancellationReason ? ': ' + order.cancellationReason : '.'}}</p> }
          @if(order.status==='CANCELLED'&&order.cancellationPolicyVersion){<p><strong>Cancellation charge:</strong> {{(order.cancellationChargePaise||0)/100|currency:'INR'}} @if(order.cancellationWaivedAt){· waived by an administrator}@else if(order.paymentMethod==='CASH_ON_PICKUP'&&(order.cancellationChargePaise||0)>0){· uncollected assessment only}</p>@if(order.cancellationRefundPaise!==null&&order.cancellationRefundPaise!==undefined){<p><strong>Refund due:</strong> {{order.cancellationRefundPaise/100|currency:'INR'}} · provider status is shown separately below.</p>}}
          <p><strong>Payment:</strong> {{ paymentLabel(order) }}</p><p><strong>Pickup details:</strong> {{ order.pickupInstructions || 'Contact the chef to coordinate pickup.' }}</p>
          @if (order.paymentMethod === 'RAZORPAY' && order.paymentStatus === 'PENDING' && order.status !== 'CANCELLED') { <button (click)="pay(order)" [disabled]="paying() === order.id">{{ paying() === order.id ? 'Opening payment…' : 'Pay with Razorpay' }}</button> }
          <div class="order-actions">
            @if (canRequestCancellation(order)) { <button (click)="previewCancellation(order)" [disabled]="cancelling() === order.id || previewLoading() === order.id">{{ previewLoading() === order.id ? 'Checking…' : 'Cancel order' }}</button> }
            <a [routerLink]="['/complaints']" [queryParams]="{ orderId: order.id }">Report an issue</a>
            <a [routerLink]="['/inbox']" [queryParams]="{ orderId: order.id }">Message the chef</a>
          </div>
          @if(cancellationPreviews()[order.id];as preview){<section class="cancel-preview" aria-label="Cancellation confirmation"><h3>Cancellation details</h3><p>{{preview.reason}}</p><dl><div><dt>Order total</dt><dd>{{preview.orderTotalPaise/100|currency:'INR'}}</dd></div><div><dt>Cancellation charge</dt><dd>{{preview.chargePaise/100|currency:'INR'}} ({{preview.chargePercent}}%)</dd></div><div><dt>Eligible refund</dt><dd>{{preview.refundablePaise/100|currency:'INR'}}</dd></div></dl>@if(preview.paymentMethod==='CASH_ON_PICKUP'&&preview.chargePaise>0){<p>This amount is an uncollected assessment. It will not be charged or treated as a debt.</p>}<button (click)="confirmCancellation(order,preview)" [disabled]="cancelling()===order.id||!preview.cancellable">{{cancelling()===order.id?'Cancelling…':preview.cancellable?'Confirm cancellation':'Cancellation unavailable'}}</button><button class="secondary" (click)="dismissCancellation(order.id)" [disabled]="cancelling()===order.id">Keep order</button></section>}
          @if(order.status==='READY_FOR_PICKUP' && ((order.paymentMethod==='RAZORPAY' && order.paymentStatus==='PAID') || (order.paymentMethod==='CASH_ON_PICKUP' && order.paymentStatus==='COLLECTED'))){
            @if(pickupCodes()[order.id];as pickup){@if(pickupIsActive(pickup.expiresAt)){<p class="pickup-code" role="status">Pickup code <strong>{{pickup.code}}</strong> · show this code to your chef.</p><p>Code expires in {{pickupRemaining(pickup.expiresAt)}}.</p>}@else{<p class="notice">This pickup code expired. You may request a replacement.</p>}}
            <button (click)="requestPickupCode(order)" [disabled]="pickupRequest()===order.id || (pickupCodes()[order.id] && pickupIsActive(pickupCodes()[order.id].expiresAt))">{{pickupRequest()===order.id?'Generating…':pickupCodes()[order.id]?'Request replacement code':'Get pickup code'}}</button>
          }
          @if(order.status==='READY_FOR_PICKUP' && order.paymentMethod==='RAZORPAY' && order.paymentStatus!=='PAID'){<p class="notice">Pickup code is available after online payment is confirmed.</p>}
          @if(order.status==='READY_FOR_PICKUP' && order.paymentMethod==='CASH_ON_PICKUP' && order.paymentStatus!=='COLLECTED'){<p class="notice">Your chef must confirm cash collection before a pickup code is available.</p>}
          @if(order.status==='FULFILLED'){<form class="review-form" (ngSubmit)="submitReview(order)"><label>Rate this meal<select name="rating-{{order.id}}" [(ngModel)]="reviewRatings[order.id]"><option [ngValue]="5">5 · Excellent</option><option [ngValue]="4">4 · Good</option><option [ngValue]="3">3 · Okay</option><option [ngValue]="2">2 · Poor</option><option [ngValue]="1">1 · Very poor</option></select></label><label>Optional review<textarea name="review-{{order.id}}" maxlength="2000" [(ngModel)]="reviewText[order.id]"></textarea></label><button type="submit" [disabled]="reviewPosting()===order.id">{{reviewPosting()===order.id?'Saving…':reviews()[order.id]?'Update my review':'Submit verified review'}}</button>@if(reviews()[order.id]){<small>Your review is {{reviews()[order.id].status.toLowerCase()}} and can be edited here.</small>}</form>}
          @if (order.status === 'CANCELLED' && order.paymentMethod === 'RAZORPAY') { <button (click)="loadRefunds(order.id)">Check refund status</button>@for (refund of refunds()[order.id] || []; track refund.id) { <p><strong>Refund:</strong> {{ refund.amountPaise / 100 | currency:'INR' }} · {{ refund.status.replaceAll('_', ' ').toLowerCase() }}</p> } }
        </article>
      } }
      @if (message()) { <p class="success" role="status">{{ message() }}</p> }
    </main>
  `,
  styles: [`
    :host{display:block;min-height:100vh;background:var(--surface,#fbf8f5);color:var(--text,#2c2420)}:host-context([data-theme='dark']){background:var(--sc-page);color:var(--sc-ink)}.page{width:min(1480px,calc(100% - 48px));max-width:none;margin:auto;padding:26px}header,.order-head{display:flex;justify-content:space-between;align-items:center;gap:14px}header{margin-bottom:48px}.brand{font-weight:800;font-size:1.2rem;color:var(--sc-brand)}nav{display:flex;gap:18px}a{color:var(--sc-brand);text-decoration:none}.eyebrow{color:var(--sc-brand);font-size:.75rem;font-weight:700;letter-spacing:.1em;text-transform:uppercase}h1{font-size:3rem;margin:.2em 0}.lead{color:var(--sc-muted)}.order,.empty{background:var(--card,#fff);border:1px solid var(--sc-line);border-radius:16px;padding:22px;margin:16px 0}.order-head h2{margin:0}.order-head p:not(.eyebrow),.order>p{color:var(--sc-muted)}.status{background:var(--sc-accent-soft);color:var(--sc-brand);border-radius:30px;padding:8px 11px;font-size:.78rem;white-space:nowrap}.details{display:flex;gap:20px;flex-wrap:wrap;border-block:1px solid #eee4dd;padding:14px 0}.order button{background:transparent;border:1px solid #bd2f2f;color:var(--sc-danger);border-radius:8px;padding:9px 13px;cursor:pointer;margin:5px 8px 5px 0}.order button:disabled{opacity:.5}.notice,.error,.success{padding:14px;background:var(--card,#fff);border-radius:10px}.error{color:var(--sc-danger)}.success{color:var(--sc-community);background:var(--sc-success-bg)}.pickup-code{padding:12px;border-radius:10px;background:var(--sc-success-bg);color:var(--sc-community)}.pickup-code strong{letter-spacing:.2em;font-size:1.2rem}.tracker{margin:18px 0;padding:16px;border-radius:14px;background:var(--muted-surface,#fff8ee)}.segments{display:grid;grid-template-columns:repeat(5,1fr);gap:5px}.segment{height:7px;border-radius:5px;background:#d9d2cc}.segment.done,.segment.current{background:#b42318}.segment.current{animation:current-pulse 1.8s ease-in-out infinite}.stage-list{display:grid;grid-template-columns:repeat(5,minmax(0,1fr));gap:8px;list-style:none;padding:12px 0 0;margin:0}.stage-list li{display:grid;justify-items:center;text-align:center;gap:4px;color:var(--sc-muted);font-size:.75rem}.stage-list li.done,.stage-list li.current{color:var(--sc-brand)}.stage-icon{font-size:1.35rem}.stage-list time{font-size:.68rem;color:var(--sc-muted)}.stage-message{font-weight:700;margin:12px 0 2px}.cancel-preview{background:var(--muted-surface,#fff8ee);padding:16px;border-radius:12px;margin:12px 0}.cancel-preview dl{display:grid;grid-template-columns:repeat(3,1fr);gap:12px}.cancel-preview dt{font-size:.78rem;color:var(--sc-muted)}.cancel-preview dd{font-weight:700;margin:3px 0}.secondary{margin-left:6px!important}.cancelled-state{padding:12px;background:var(--sc-danger-bg);border-radius:10px}.review-form{display:grid;gap:9px;margin:14px 0;padding:14px;border-radius:10px;background:var(--muted-surface,#fff8ee)}.review-form label{display:grid;gap:5px;font-size:.8rem;font-weight:700}.review-form select,.review-form textarea{padding:9px;border:1px solid var(--sc-line);border-radius:7px;font:inherit}.review-form textarea{min-height:60px}@keyframes current-pulse{50%{opacity:.45}}@media(prefers-reduced-motion:reduce){.segment.current{animation:none}}@media(max-width:640px){.page{padding:16px}.order-head{align-items:flex-start;flex-direction:column}h1{font-size:2.4rem}.stage-list{grid-template-columns:1fr;gap:6px}.stage-list li{grid-template-columns:30px 1fr auto;justify-items:start;text-align:left}.segments{grid-template-columns:1fr;gap:3px}.segment{height:4px}.cancel-preview dl{grid-template-columns:1fr}.cancel-preview button{width:100%;margin:5px 0}}
  `],
})
/** Presents server-owned order/payment state; a resident action never marks a payment captured locally. */
export class OrdersPage {
  private readonly api = inject(ApiService);
  private readonly razorpay = inject(RazorpayCheckoutService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  readonly orders = signal<FoodOrder[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly message = signal('');
  readonly cancelling = signal('');
  readonly paying = signal('');
  readonly refunds = signal<Record<string, RefundRecord[]>>({});
  readonly pickupCodes=signal<Record<string,{code:string;expiresAt:string}>>({});readonly pickupRequest=signal('');readonly reviewPosting=signal('');readonly reviewed=signal<Record<string,boolean>>({});
  readonly reviews=signal<Record<string,import('../services/api.service').Review>>({});
  readonly cancellationPreviews=signal<Record<string,CancellationPreview>>({});
  readonly previewLoading=signal('');
  readonly clockNow=signal(Date.now());
  readonly stages=[{status:'PLACED',label:'Order placed',icon:'🛍️'},{status:'ACCEPTED',label:'Chef accepted',icon:'👩‍🍳'},{status:'PREPARING',label:'Preparing food',icon:'🍲'},{status:'READY_FOR_PICKUP',label:'Ready for pickup',icon:'🥡'},{status:'FULFILLED',label:'Order collected',icon:'✓'}] as const;
  private polling?:Subscription;
  private orderRequestActive=false;
  private trackedSessionId:string|null=null;
  reviewRatings:Record<string,number>={};reviewText:Record<string,string>={};

  constructor() {
    this.load();
    interval(1000).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => { if(Object.values(this.pickupCodes()).some(pickup=>new Date(pickup.expiresAt).getTime()>this.clockNow())||this.orders().some(order=>(order.status==='ACCEPTED'||order.status==='PREPARING')&&(this.freeCancellationDeadline(order)||0)>=this.clockNow()))this.clockNow.set(Date.now()); });
    effect(() => {
      const userId = this.auth.currentUser()?.id;
      this.auth.sessionVersion();
      if(this.trackedSessionId!==userId){
        this.trackedSessionId=userId||null;
        this.orders.set([]);this.refunds.set({});this.reviews.set({});this.cancellationPreviews.set({});this.pickupCodes.set({});
        this.error.set('');this.message.set('');this.previewLoading.set('');this.cancelling.set('');this.pickupRequest.set('');this.paying.set('');
      }
      this.polling?.unsubscribe();
      this.polling = undefined;
      if (!userId) return;
      const expectedVersion=this.auth.sessionVersion();
      this.polling=interval(15000).pipe(exhaustMap(() => {
        if(this.orderRequestActive)return EMPTY;
        this.orderRequestActive=true;
        return this.api.myOrders().pipe(
          timeout({first:10_000}),
          catchError(()=>{if(this.auth.currentUser()?.id===userId&&this.auth.sessionVersion()===expectedVersion)this.error.set('Live order updates are temporarily unavailable; the last confirmed status remains visible.');return EMPTY;}),
          finalize(()=>this.orderRequestActive=false));
      }), takeUntilDestroyed(this.destroyRef)).subscribe({
        next: orders => {
          if(this.auth.currentUser()?.id!==userId||this.auth.sessionVersion()!==expectedVersion)return;
          this.orders.set(orders);
          this.prunePickupCodes(orders);
          if(this.error()==='Live order updates are temporarily unavailable; the last confirmed status remains visible.')this.error.set('');
          this.refreshStaleCancellationQuotes(orders);
          if(!orders.some(order=>this.isActive(order.status))){this.polling?.unsubscribe();this.polling=undefined;}
        },
        error: () => { /* Preserve the last confirmed order state; the next interval retries without overlap. */ },
      });
    });
  }

  load(): void {
    if(this.orderRequestActive)return;
    this.orderRequestActive=true;
    const expectedUserId=this.auth.currentUser()?.id;
    const expectedVersion=this.auth.sessionVersion();
    this.api.myOrders().subscribe({
      next: orders => { this.orderRequestActive=false;if(this.auth.currentUser()?.id!==expectedUserId||this.auth.sessionVersion()!==expectedVersion)return;this.orders.set(orders);this.prunePickupCodes(orders);this.refreshStaleCancellationQuotes(orders); this.loading.set(false);this.loadReviews(orders,expectedUserId,expectedVersion);orders.filter(order=>order.status==='CANCELLED'&&order.paymentMethod==='RAZORPAY'&&order.paymentStatus==='PAID').forEach(order=>this.loadRefunds(order.id)); },
      error: () => { this.orderRequestActive=false;if(this.auth.sessionVersion()!==expectedVersion)return;this.error.set('Order history could not be loaded.'); this.loading.set(false); },
    });
  }

  /** Fetches optional review drafts only while the same authenticated session remains active. */
  private loadReviews(orders:FoodOrder[],userId:string|undefined,version:number):void{
    orders.filter(order=>order.status==='FULFILLED').forEach(order=>this.api.myReview(order.id).subscribe({
      next:review=>{if(!review||this.auth.currentUser()?.id!==userId||this.auth.sessionVersion()!==version)return;this.reviews.update(current=>({...current,[order.id]:review}));this.reviewRatings[order.id]=review.rating;this.reviewText[order.id]=review.body||'';},
      error:()=>{/* A fulfilled order remains reviewable if its review lookup fails. */},
    }));
  }

  /** Keeps the five display stages aligned with the Marketplace order-status enum. */
  stageIndex(status:FoodOrder['status']):number{return status==='CANCELLED'?-1:this.stages.findIndex(stage=>stage.status===status);}
  /** Reads only backend transition timestamps; missing historical times remain empty rather than guessed. */
  stageTime(order:FoodOrder,status:string):string|null{return status==='PLACED'?order.createdAt:status==='ACCEPTED'?order.acceptedAt||null:status==='PREPARING'?order.preparingAt||null:status==='READY_FOR_PICKUP'?order.readyForPickupAt||null:status==='FULFILLED'?order.fulfilledAt||null:null;}
  stageMessage(status:FoodOrder['status']):string{return ({PLACED:'Your pickup request is with the chef.',ACCEPTED:'The chef accepted your order.',PREPARING:'Your food is being prepared.',READY_FOR_PICKUP:'Your meal is ready for society pickup.',FULFILLED:'Your order was collected.',CANCELLED:'This order was cancelled.'})[status];}
  canRequestCancellation(order:FoodOrder):boolean{return ['PLACED','ACCEPTED','PREPARING','READY_FOR_PICKUP'].includes(order.status);}
  freeCancellationDeadline(order:FoodOrder):number|null{return order.acceptedAt?new Date(order.acceptedAt).getTime()+5*60_000:null;}
  freeWindowRemaining(order:FoodOrder):string{const seconds=Math.max(0,Math.ceil(((this.freeCancellationDeadline(order)||0)-this.clockNow())/1000));return `${Math.floor(seconds/60)}:${String(seconds%60).padStart(2,'0')}`;}
  /** Counts down from the server-issued expiry without generating or extending a pickup code locally. */
  pickupRemaining(expiresAt:string):string{const seconds=Math.max(0,Math.ceil((new Date(expiresAt).getTime()-this.clockNow())/1000));return `${Math.floor(seconds/60)}:${String(seconds%60).padStart(2,'0')}`;}
  pickupIsActive(expiresAt:string):boolean{return new Date(expiresAt).getTime()>this.clockNow();}
  private isActive(status:FoodOrder['status']):boolean{return ['PLACED','ACCEPTED','PREPARING','READY_FOR_PICKUP'].includes(status);}
  private prunePickupCodes(orders:FoodOrder[]):void{this.pickupCodes.update(codes=>{const next={...codes};for(const orderId of Object.keys(next)){if(!orders.some(order=>order.id===orderId&&order.status==='READY_FOR_PICKUP'))delete next[orderId];}return next;});}
  private refreshStaleCancellationQuotes(orders:FoodOrder[]):void{
    for(const [orderId,quote] of Object.entries(this.cancellationPreviews())){
      const current=orders.find(order=>order.id===orderId);
      if(!current||!this.canRequestCancellation(current)){this.dismissCancellation(orderId);continue;}
      if(current.updatedAt&&current.updatedAt!==quote.quotedOrderUpdatedAt)this.previewCancellation(current);
    }
  }

  label(status: string): string { return status.replaceAll('_', ' ').toLowerCase(); }

  paymentLabel(order: FoodOrder): string {
    if (order.paymentMethod === 'RAZORPAY') return order.paymentStatus === 'PAID' ? 'Razorpay · paid' : `Razorpay · ${this.label(order.paymentStatus || 'PENDING')}`;
    if (order.status === 'CANCELLED' && order.paymentStatus !== 'COLLECTED') return 'Cash order cancelled · no cash collected';
    return order.paymentStatus === 'COLLECTED' ? 'Cash on pickup · collected' : 'Cash on pickup · due at collection';
  }

  loadRefunds(orderId: string): void {
    const sessionVersion=this.auth.sessionVersion(),userId=this.auth.currentUser()?.id;
    this.api.refundHistory(orderId).subscribe({
      next: records => {if(this.auth.currentUser()?.id===userId&&this.auth.sessionVersion()===sessionVersion)this.refunds.update(current => ({ ...current, [orderId]: records }));},
      error: () => {if(this.auth.sessionVersion()===sessionVersion)this.error.set('Refund status is temporarily unavailable.');},
    });
  }

  requestPickupCode(order:FoodOrder):void{const userId=this.auth.currentUser()?.id,sessionVersion=this.auth.sessionVersion();this.pickupRequest.set(order.id);this.error.set('');this.api.pickupCode(order.id).subscribe({next:value=>{if(this.auth.currentUser()?.id!==userId||this.auth.sessionVersion()!==sessionVersion)return;this.pickupRequest.set('');this.pickupCodes.update(codes=>({...codes,[order.id]:{code:value.code,expiresAt:value.expiresAt}}));},error:response=>{if(this.auth.sessionVersion()!==sessionVersion)return;this.pickupRequest.set('');this.error.set(response.status===409?'A pickup code is unavailable yet or an active code already exists. Check the order status and retry after the current code expires.':'Pickup code is unavailable. Confirm payment or cash collection and try again.');}});}

  submitReview(order:FoodOrder):void{const rating=Number(this.reviewRatings[order.id]??5);if(rating<1||rating>5||this.reviewPosting())return;const userId=this.auth.currentUser()?.id,sessionVersion=this.auth.sessionVersion();this.reviewPosting.set(order.id);this.error.set('');const existing=this.reviews()[order.id];const save=existing?this.api.editReview(existing.id,rating,this.reviewText[order.id]):this.api.submitReview(order.id,rating,this.reviewText[order.id]);save.subscribe({next:review=>{if(this.auth.currentUser()?.id!==userId||this.auth.sessionVersion()!==sessionVersion)return;this.reviewPosting.set('');this.reviews.update(values=>({...values,[order.id]:review}));},error:response=>{if(this.auth.sessionVersion()!==sessionVersion)return;this.reviewPosting.set('');this.error.set(response.status===409?'A review is allowed once per fulfilled order.':'Your review could not be saved.');}});}

  pay(order: FoodOrder): void {
    this.paying.set(order.id);
    this.error.set('');
    this.api.createRazorpayOrder(order.id).subscribe({
      next: payment => {
        if (!payment.publicKeyId || !payment.providerOrderId) {
          this.paymentError('Razorpay test mode is not configured.');
          return;
        }
        let checkoutSettled = false;
        const reportCheckoutError = (message: string) => {
          if (checkoutSettled) return;
          checkoutSettled = true;
          this.paymentError(message);
        };
        this.razorpay.open({
          key: payment.publicKeyId,
          amount: payment.amountPaise,
          currency: 'INR',
          name: 'SocietyCrave',
          description: order.title,
          order_id: payment.providerOrderId,
          handler: response => {
            if (checkoutSettled) return;
            checkoutSettled = true;
            this.api.verifyRazorpayPayment({
              orderId: order.id,
              providerOrderId: response.razorpay_order_id,
              providerPaymentId: response.razorpay_payment_id,
              signature: response.razorpay_signature,
            }).subscribe({
              next: verified => {
                if (!verified.signatureVerified || verified.status !== 'CAPTURED') {
                  this.paymentError('Payment could not be verified by SocietyCrave.');
                  return;
                }
                this.paying.set('');
                this.message.set('Payment verified.');
                this.load();
              },
              error: () => this.paymentError('Payment could not be verified yet. Please retry from this order.'),
            });
          },
          onPaymentFailed: () => reportCheckoutError('Razorpay could not complete the payment. You can retry this order.'),
          modal: { ondismiss: () => reportCheckoutError('Payment window closed. The order remains pending.') },
        }).catch(() => reportCheckoutError('Razorpay checkout could not be loaded.'));
      },
      error: () => this.paymentError('Razorpay test mode is unavailable. Please retry later.'),
    });
  }

  private paymentError(message: string): void {
    this.paying.set('');
    this.error.set(message);
    this.load();
  }

  /** Requests a fresh server quote immediately before showing cancellation confirmation. */
  previewCancellation(order:FoodOrder):void{if(this.previewLoading()===order.id)return;const userId=this.auth.currentUser()?.id,sessionVersion=this.auth.sessionVersion();this.previewLoading.set(order.id);this.error.set('');this.api.cancellationPreview(order.id).subscribe({next:preview=>{if(this.auth.currentUser()?.id!==userId||this.auth.sessionVersion()!==sessionVersion)return;this.previewLoading.set('');const latest=this.orders().find(current=>current.id===order.id);if(latest?.updatedAt&&latest.updatedAt!==preview.quotedOrderUpdatedAt){this.error.set('The order changed while the quote loaded. Refresh the order and request a new quote.');this.load();return;}this.cancellationPreviews.update(rows=>({...rows,[order.id]:preview}));},error:()=>{if(this.auth.sessionVersion()!==sessionVersion)return;this.previewLoading.set('');this.error.set('A current cancellation quote is unavailable. Refresh the order and try again.');}});}
  dismissCancellation(orderId:string):void{this.cancellationPreviews.update(rows=>{const next={...rows};delete next[orderId];return next;});}

  /** Confirms only the quoted order version; a concurrent status change forces a new quote. */
  confirmCancellation(order:FoodOrder,preview:CancellationPreview):void{
    const userId=this.auth.currentUser()?.id,sessionVersion=this.auth.sessionVersion();
    this.cancelling.set(order.id);
    this.error.set('');
    this.api.cancelOrder(order.id,preview).subscribe({
      next: () => { if(this.auth.currentUser()?.id!==userId||this.auth.sessionVersion()!==sessionVersion)return;this.cancelling.set('');this.dismissCancellation(order.id); this.load(); },
      error: response => {
        if(this.auth.sessionVersion()!==sessionVersion)return;
        this.cancelling.set('');
        if(response.status===409){this.error.set('The order changed while you were reviewing it. A fresh cancellation quote has been loaded.');this.previewCancellation(order);}
        else this.error.set('The cancellation could not be completed. Please retry.');
      },
    });
  }
}
