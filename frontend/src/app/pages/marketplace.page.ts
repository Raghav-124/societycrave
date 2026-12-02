import { CommonModule } from '@angular/common';
import { Component, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ApiService, ChefRatingSummary, FoodOrder, FoodType, Listing, Membership, Review } from '../services/api.service';
import { AccountMenuComponent } from '../components/account-menu.component';
import { BrandComponent } from '../components/brand.component';
import { RazorpayCheckoutService } from '../services/razorpay-checkout.service';
import { CustomizationGroup } from '../services/api.service';
import { AuthService } from '../services/auth.service';
import { SocietyContextService } from '../services/society-context.service';

@Component({
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, AccountMenuComponent, BrandComponent],
  template: `
    <main class="page marketplace-page">
      <header><app-brand link="/dashboard" /><nav><a routerLink="/orders">My orders</a><app-account-menu /></nav></header>
      <section class="intro"><p class="eyebrow">The neighbourhood menu</p><h1>Made close to home.</h1><p>Pickup orders from home chefs in your selected society.</p></section>
      @if (memberships().length > 1) {
        <label class="society-select">Shop in
          <select [value]="societyId()" (change)="selectSocietyFromEvent($event)">
            <option value="">Choose an active society</option>
            @for (membership of memberships(); track membership.id) { <option [value]="membership.societyId">{{ membership.societyName }} · {{ membership.locality }}</option> }
          </select>
        </label>
      }
      <div class="filters"><input aria-label="Search meals" placeholder="Search meals, ingredients or cuisine" [(ngModel)]="query"><select aria-label="Filter by food category" [(ngModel)]="category"><option value="">All categories</option>@for (item of categories(); track item) { <option [value]="item">{{ item.replaceAll('_',' ') }}</option> }</select><select aria-label="Filter dietary type" [(ngModel)]="dietaryFilter"><option value="">All dietary types</option><option value="VEGETARIAN">Vegetarian</option><option value="NON_VEGETARIAN">Non-vegetarian</option></select></div>
      <fieldset class="payment-choice"><legend>Payment</legend><label><input type="radio" name="paymentMethod" value="CASH_ON_PICKUP" [(ngModel)]="paymentMethod"> Cash on pickup</label><label><input type="radio" name="paymentMethod" value="RAZORPAY" [(ngModel)]="paymentMethod"> Razorpay test mode</label></fieldset>
      <section class="cancellation-policy"><h2>Cancellation policy</h2><p>Free before chef acceptance and within five minutes after acceptance. After five minutes and before pickup readiness, the charge is 25%; when ready for pickup, it is 80%. Collected orders cannot be cancelled. Chef cancellations are free.</p><p>Cash cancellation assessments are recorded separately; they are not collected and do not create a customer debt.</p><label><input type="checkbox" [(ngModel)]="cancellationPolicyAcknowledged"> I have read and accept this cancellation policy.</label></section>
      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
      @if (loading()) { <p class="notice">Loading real menus…</p> }
      @else if (!societyId()) { <p class="empty">Select a society with an active membership to see its menu.</p> }
      @else if (filtered().length === 0) { <p class="empty">No meals match this menu or filter right now.</p> }
      @else {
        <section class="grid">@for (listing of filtered(); track listing.id) {
          <article class="card"><div class="art">@if(listing.photoUrl){<img [src]="listing.photoUrl" [alt]="listing.title" loading="lazy"/>}@else{<span aria-label="Chef has not added a food photo">Photo not added</span>}</div><div class="card-body"><div class="topline"><span class="eyebrow">{{ listing.foodCategory || listing.chefFoodCategories || 'Home-cooked' }}</span><span class="portions">{{ listing.availableQuantity }} portions</span></div><h2>{{ listing.title }}</h2><p>{{ listing.description }}</p><p class="chef">By {{ listing.chefName }} · {{ listing.cuisine || listing.chefCuisineSpecialties }}</p>@if(listing.foodType&&listing.foodType!=='UNSPECIFIED'){<p class="food-type">{{listing.foodType==='VEGETARIAN'?'Vegetarian':'Non-vegetarian'}}</p>}@if(listing.ingredients){<p><strong>Ingredients:</strong> {{listing.ingredients}}</p>}@if(listing.allergenInformation){<p><strong>Allergen information:</strong> {{listing.allergenInformation}}</p>}@if(listing.pickupAvailableFrom&&listing.pickupAvailableUntil){<p class="pickup-window">Pickup window: {{listing.pickupAvailableFrom}}–{{listing.pickupAvailableUntil}}</p>}<p class="pickup"><strong>Pickup:</strong> {{ listing.pickupInstructions || 'Coordinate pickup with the chef after ordering.' }}</p>
            @if(ratingSummaries()[listing.chefId];as rating){<p class="rating" aria-label="Chef rating">★ {{rating.average|number:'1.1-1'}} · {{rating.count}} verified reviews</p>}
            <button class="plain-button" type="button" (click)="toggleFavourite(listing)">{{ favouriteListings().has(listing.id) ? '♥ Saved' : '♡ Save meal' }}</button>
            <button class="plain-button" type="button" (click)="toggleChefFavourite(listing)">{{favouriteChefs().has(listing.chefId)?'♥ Chef saved':'♡ Save chef'}}</button>
            <button class="plain-button" type="button" (click)="toggleReviews(listing)">{{reviewOpen()[listing.id]?'Hide reviews':'Read reviews'}}</button>
            @if(reviewOpen()[listing.id]){@if(reviewLoading()===listing.id){<p class="notice">Loading verified reviews…</p>}@for(review of listingReviews()[listing.id]||[];track review.id){<blockquote class="listing-review"><strong>{{review.rating}} / 5</strong><p>{{review.body||'Rated after a fulfilled order.'}}</p><small>{{review.createdAt|date:'mediumDate'}}</small></blockquote>}@if(!reviewLoading()&&!(listingReviews()[listing.id]||[]).length){<p class="notice">No published reviews yet.</p>}}
            @if(customOpen()[listing.id]){@if(customLoading()===listing.id){<p class="notice">Loading food options…</p>}@for(group of customizations()[listing.id]||[];track group.id){<fieldset class="custom-group"><legend>{{group.name}} @if(group.required){<small>Required</small>}</legend>@for(option of group.options;track option.id){<label><input [type]="group.allowsMultiple?'checkbox':'radio'" [name]="group.allowsMultiple?'options-'+group.id:'group-'+group.id" [checked]="isOptionSelected(listing.id,option.id)" (change)="selectOption(listing.id,group,option.id,$event)"><span>{{option.label}} @if(option.priceAdjustmentPaise){(+{{option.priceAdjustmentPaise/100|currency:'INR'}})}</span></label>}</fieldset>}<label class="instructions">Special instructions<textarea maxlength="1000" [value]="specialInstructions()[listing.id]||''" (input)="setSpecialInstructions(listing.id,$event)" placeholder="Optional request for the chef"></textarea></label>}
            <button class="plain-button" type="button" (click)="configureListing(listing)">{{customOpen()[listing.id]?'Hide options':customLoaded()[listing.id]?'Change options':'Choose options / instructions'}}</button>
            <div class="buy"><strong>{{ finalUnitPrice(listing)/100 | currency:'INR' }}</strong><div><label [for]="'qty-' + listing.id" class="sr-only">Quantity for {{ listing.title }}</label><input [id]="'qty-' + listing.id" type="number" min="1" [max]="listing.availableQuantity" [(ngModel)]="quantities[listing.id]" [disabled]="listing.availableQuantity < 1"></div><button (click)="order(listing)" [disabled]="processing() === listing.id || listing.availableQuantity < 1">{{ processing() === listing.id ? paymentMethod === 'RAZORPAY' ? 'Opening payment…' : 'Placing…' : listing.availableQuantity < 1 ? 'Sold out' : paymentMethod === 'RAZORPAY' ? 'Pay & request' : 'Request pickup' }}</button></div></div></article>
        }</section>
      }
      @if (message()) { <p class="success" role="status">{{ message() }} <a routerLink="/orders">View orders</a></p> }
    </main>
  `,
  styles: [],
})
/** Combines resident discovery and checkout UI while leaving price, stock and payment authority on the server. */
export class MarketplacePage {
  private readonly api = inject(ApiService);
  private readonly route = inject(ActivatedRoute);
  private readonly razorpay = inject(RazorpayCheckoutService);
  private readonly auth = inject(AuthService);
  private readonly societyContext = inject(SocietyContextService);
  readonly memberships = signal<Membership[]>([]);
  readonly societyId = signal('');
  readonly listings = signal<Listing[]>([]);
  readonly loading = signal(false);
  readonly error = signal('');
  readonly message = signal('');
  readonly processing = signal('');
  readonly customizations=signal<Record<string,CustomizationGroup[]>>({});readonly customOpen=signal<Record<string,boolean>>({});readonly customLoaded=signal<Record<string,boolean>>({});readonly customLoading=signal('');readonly favouriteListings=signal<Set<string>>(new Set());readonly favouriteChefs=signal<Set<string>>(new Set());readonly selectedOptions=signal<Record<string,string[]>>({});readonly specialInstructions=signal<Record<string,string>>({});
  readonly ratingSummaries=signal<Record<string,ChefRatingSummary>>({});readonly listingReviews=signal<Record<string,Review[]>>({});readonly reviewOpen=signal<Record<string,boolean>>({});readonly reviewLoading=signal('');
  paymentMethod: 'CASH_ON_PICKUP' | 'RAZORPAY' = 'CASH_ON_PICKUP';
  cancellationPolicyAcknowledged = false;
  query = '';
  category = '';
  dietaryFilter: '' | FoodType = '';
  quantities: Record<string, number> = {};
  private menuRequestGeneration = 0;
  private readonly contextReady = signal(false);

  constructor() {
    effect(() => {
      const contextSociety = this.societyContext.activeSocietyId();
      this.societyContext.revision();
      if (!this.contextReady() || contextSociety === this.societyId()) return;
      this.applySociety(contextSociety);
    });
    const requestedSociety = this.route.snapshot.queryParamMap.get('societyId') || '';
    this.api.activeMemberships().subscribe({
      next: memberships => {
        const active = memberships.filter(item => item.status === 'ACTIVE');
        this.memberships.set(active);
        const validRequested = active.some(item => item.societyId === requestedSociety) ? requestedSociety : '';
        const userId = this.auth.currentUser()?.id;
        const remembered = userId ? this.societyContext.initialize(userId, active) : '';
        const selected = validRequested || remembered;
        this.contextReady.set(true);
        if (selected && userId) this.societyContext.select(userId, selected, active);
        else if (selected) this.applySociety(selected);
      },
      error: () => this.error.set('Membership details could not be loaded.'),
    });
  }

  selectSociety(id: string): void {
    const userId = this.auth.currentUser()?.id;
    if (!id) { this.menuRequestGeneration++; this.societyId.set(''); this.listings.set([]); this.loading.set(false); return; }
    if (!this.memberships().some(membership => membership.status === 'ACTIVE' && membership.societyId === id)) return;
    if (userId && !this.societyContext.select(userId, id, this.memberships())) return;
    this.applySociety(id);
  }

  /** Clears society-scoped view state before loading the membership-confirmed new menu. */
  private applySociety(id: string): void {
    if (id && !this.memberships().some(membership => membership.status === 'ACTIVE' && membership.societyId === id)) return;
    this.societyId.set(id);
    this.listings.set([]);
    this.favouriteListings.set(new Set()); this.favouriteChefs.set(new Set());
    this.ratingSummaries.set({}); this.listingReviews.set({}); this.reviewOpen.set({});
    this.customizations.set({}); this.customOpen.set({}); this.customLoaded.set({}); this.selectedOptions.set({});
    this.message.set('');
    if (!id) return;
    this.loading.set(true);
    this.error.set('');
    this.refreshMenu(id);
  }

  /** Keeps the society selector typed while leaving membership validation to the service API. */
  selectSocietyFromEvent(event: Event): void {
    if (event.target instanceof HTMLSelectElement) this.selectSociety(event.target.value);
  }

  private refreshMenu(id: string): void {
    const generation = ++this.menuRequestGeneration;
    this.loading.set(true);
    this.api.discover(id).subscribe({
      next: listings => {
        if(generation!==this.menuRequestGeneration||id!==this.societyId())return;
        this.listings.set(listings); this.loading.set(false);
        const listingIds=new Set(listings.map(item=>item.id));const chefIds=new Set(listings.map(item=>item.chefId));
        this.api.favourites().subscribe({next:items=>{if(generation!==this.menuRequestGeneration||id!==this.societyId())return;this.favouriteListings.set(new Set(items.filter(item=>item.listingId&&listingIds.has(item.listingId)).map(item=>item.listingId!)));this.favouriteChefs.set(new Set(items.filter(item=>item.chefId&&chefIds.has(item.chefId)).map(item=>item.chefId!)));},error:()=>{/* Favourite availability never blocks the society menu. */}});
        for(const chefId of chefIds){this.api.chefRating(chefId).subscribe({next:rating=>{if(generation===this.menuRequestGeneration)this.ratingSummaries.update(current=>({...current,[chefId]:rating}));},error:()=>{/* A rating lookup must not hide otherwise available food listings. */}});}
      },
      error: () => { if(generation!==this.menuRequestGeneration||id!==this.societyId())return;if (!this.error()) this.error.set('The selected society menu could not be loaded.'); this.loading.set(false); },
    });
  }

  categories(): string[] {
    return [...new Set(this.listings().flatMap(listing =>
      [listing.foodCategory || '', listing.cuisine || '', ...`${listing.chefCuisineSpecialties},${listing.chefFoodCategories}`.split(',')].map(value => value.trim()).filter(Boolean)))].sort();
  }

  filtered(): Listing[] {
    const query = this.query.trim().toLowerCase();
    return this.listings().filter(listing => {
      const textMatch = !query || `${listing.title} ${listing.description} ${listing.chefName} ${listing.cuisine||''} ${listing.ingredients||''}`.toLowerCase().includes(query);
      const tags = `${listing.chefCuisineSpecialties},${listing.chefFoodCategories}`.toLowerCase();
      return textMatch && (!this.category || tags.includes(this.category.toLowerCase()) || listing.foodCategory===this.category || listing.cuisine===this.category)
        && (!this.dietaryFilter || listing.foodType===this.dietaryFilter);
    });
  }

  configureListing(listing:Listing):void{
    if(this.customLoaded()[listing.id]){this.customOpen.update(current=>({...current,[listing.id]:!current[listing.id]}));return;}
    this.customLoading.set(listing.id);this.error.set('');
    this.api.listingCustomizations(listing.id).subscribe({next:groups=>{this.customizations.update(current=>({...current,[listing.id]:groups}));this.customLoaded.update(current=>({...current,[listing.id]:true}));this.customOpen.update(current=>({...current,[listing.id]:true}));this.customLoading.set('');},error:()=>{this.customLoading.set('');this.error.set('Food options could not be loaded. Try again.');}});
  }

  isOptionSelected(listingId:string,optionId:string):boolean{return (this.selectedOptions()[listingId]||[]).includes(optionId);}
  selectOption(listingId:string,group:CustomizationGroup,optionId:string,event:Event):void{
    const checked=event.target instanceof HTMLInputElement&&event.target.checked;
    this.selectedOptions.update(current=>{
      const existing=current[listingId]||[];const inGroup=new Set(group.options.map(option=>option.id));
      const kept=existing.filter(id=>!inGroup.has(id));
      return {...current,[listingId]:group.allowsMultiple?(checked?[...existing,optionId]:existing.filter(id=>id!==optionId)):(checked?[...kept,optionId]:kept)};
    });
  }
  setSpecialInstructions(listingId:string,event:Event):void{const target=event.target;if(target instanceof HTMLTextAreaElement)this.specialInstructions.update(current=>({...current,[listingId]:target.value}));}
  finalUnitPrice(listing:Listing):number{const selected=new Set(this.selectedOptions()[listing.id]||[]);return listing.pricePaise+(this.customizations()[listing.id]||[]).flatMap(group=>group.options).filter(option=>selected.has(option.id)).reduce((sum,option)=>sum+option.priceAdjustmentPaise,0);}
  toggleFavourite(listing:Listing):void{const active=!this.favouriteListings().has(listing.id);this.api.favouriteListing(listing.id,active).subscribe({next:()=>this.favouriteListings.update(current=>{const next=new Set(current);active?next.add(listing.id):next.delete(listing.id);return next;}),error:()=>this.error.set('This meal could not be saved. Confirm you still belong to this society.')});}
  toggleChefFavourite(listing:Listing):void{const active=!this.favouriteChefs().has(listing.chefId);this.api.favouriteChef(listing.chefId,active).subscribe({next:()=>{this.favouriteChefs.update(current=>{const next=new Set(current);active?next.add(listing.chefId):next.delete(listing.chefId);return next;});this.message.set(active?`${listing.chefName} saved to Favourites.`:`${listing.chefName} removed from Favourites.`);},error:()=>this.error.set('Chef favourite could not be changed. Confirm your active society membership.')});}
  toggleReviews(listing:Listing):void{const opening=!this.reviewOpen()[listing.id];this.reviewOpen.update(current=>({...current,[listing.id]:opening}));if(!opening||this.listingReviews()[listing.id])return;this.reviewLoading.set(listing.id);this.api.listingReviews(listing.id).subscribe({next:page=>this.listingReviews.update(current=>({...current,[listing.id]:page.items})),error:()=>this.error.set('Verified reviews could not be loaded.'),complete:()=>this.reviewLoading.set('')});}

  order(listing: Listing): void {
    if (!this.cancellationPolicyAcknowledged) {
      this.error.set('Review and acknowledge the cancellation policy before placing an order.');
      return;
    }
    const quantity = Number(this.quantities[listing.id] || 1);
    if (!Number.isInteger(quantity) || quantity < 1 || quantity > listing.availableQuantity) {
      this.error.set('Choose a valid quantity within the portions available.');
      return;
    }
    if(!this.customLoaded()[listing.id]){this.configureListing(listing);this.error.set('Review the available food options before placing this order.');return;}
    for(const group of this.customizations()[listing.id]||[]){const count=(this.selectedOptions()[listing.id]||[]).filter(id=>group.options.some(option=>option.id===id)).length;if(count<group.minSelections||count>group.maxSelections){this.error.set(`Complete the selections for ${group.name}.`);return;}}
    this.processing.set(listing.id);
    this.error.set('');
    this.message.set('');
    const payload = this.paymentMethod === 'RAZORPAY'
      ? { listingId: listing.id, quantity, societyId: listing.societyId, paymentMethod: 'RAZORPAY' as const, selectedOptionIds:this.selectedOptions()[listing.id]||[], specialInstructions:this.specialInstructions()[listing.id]||'', cancellationPolicyAcknowledged: true }
      : { listingId: listing.id, quantity, societyId: listing.societyId, selectedOptionIds:this.selectedOptions()[listing.id]||[], specialInstructions:this.specialInstructions()[listing.id]||'', cancellationPolicyAcknowledged: true };
    this.api.placeOrder(payload).subscribe({
      next: order => {
        if (this.paymentMethod === 'RAZORPAY') {
          this.startRazorpayPayment(order, listing);
          return;
        }
        this.completeOrder(listing, false);
      },
      error: response => {
        this.processing.set('');
        this.error.set(response.status === 409
          ? 'Those portions are no longer available. Refreshing the menu; please choose again.'
          : response.status === 503
            ? 'Online payments are not configured yet. Choose cash on pickup or try again later.'
            : 'Your order could not be placed. Please try again.');
        this.refreshMenu(listing.societyId);
      },
    });
  }

  private startRazorpayPayment(order: FoodOrder, listing: Listing): void {
    this.api.createRazorpayOrder(order.id).subscribe({
      next: payment => {
        if (!payment.publicKeyId || !payment.providerOrderId) {
          this.paymentError('Online payments are not configured yet. Choose cash on pickup.');
          return;
        }
        // Closing or failing the provider modal does not imply a failed charge; the order remains
        // reserved until server reconciliation checks Razorpay before expiry.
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
          description: listing.title,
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
                this.completeOrder(listing, true);
              },
              error: () => this.paymentError('Payment could not be verified yet. Check My orders shortly.'),
            });
          },
          onPaymentFailed: () => reportCheckoutError('Razorpay could not complete the payment. Your order remains pending.'),
          modal: { ondismiss: () => reportCheckoutError('Payment window closed. Your order remains pending until payment is verified.') },
        }).catch(() => reportCheckoutError('Payment checkout could not be loaded. Check My orders shortly.'));
      },
      error: () => this.paymentError('Payment setup failed. Check My orders or choose cash on pickup.'),
    });
  }

  private paymentError(message: string): void {
    this.processing.set('');
    this.error.set(message);
    this.refreshMenu(this.societyId());
  }

  private completeOrder(listing: Listing, paidOnline: boolean): void {
    this.processing.set('');
    this.message.set(paidOnline
      ? 'Payment verified and pickup request placed.'
      : 'Pickup request placed. Payment is due at collection.');
    this.refreshMenu(listing.societyId);
  }
}
