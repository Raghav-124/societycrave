import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService, CustomizationGroup, FoodCategory, FoodType, Listing, ListingInput } from '../services/api.service';
import { AccountMenuComponent } from '../components/account-menu.component';
import { BrandComponent } from '../components/brand.component';
import { AiDraftService } from '../services/ai-draft.service';
import { ImagePickerComponent } from '../components/image-picker.component';

@Component({
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, AccountMenuComponent, BrandComponent, ImagePickerComponent],
  template: `
    <main class="page"><header><app-brand link="/chef/dashboard" suffix="Chef" /><nav><a routerLink="/chef/orders">Incoming orders</a><app-account-menu /></nav></header>
      <div class="title-row"><div><p class="eyebrow">Chef workspace</p><h1>My listings</h1><p class="lead">Manage active meals and available portions.</p></div><button (click)="newListing()">Create listing</button></div>
      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
      @if (message()) { <p class="success" role="status">{{ message() }}</p> }
      @if (draftNotice()) { <p class="notice" role="status">{{ draftNotice() }}</p> }
      @if (formVisible()) {
        <form class="editor" (ngSubmit)="save()" #listingForm="ngForm">
          <div class="form-head"><h2>{{ editingId() ? 'Edit listing' : 'New listing' }}</h2><button type="button" class="plain" (click)="formVisible.set(false)">Close</button></div>
          <label>Food name<input name="title" [(ngModel)]="title" required maxlength="255"></label>
          <label>Description<textarea name="description" [(ngModel)]="description" required maxlength="2000"></textarea></label>
          <app-image-picker label="Food photo (optional)" alt="Food listing photo preview" fallback="Food photo" [existingUrl]="editingPhotoUrl" (selectedChange)="selectFoodPhoto($event)" />
          <div class="form-grid"><label>Price (INR)<input name="price" type="number" min="0.01" step="0.01" [(ngModel)]="priceRupees" required></label><label>Available portions<input name="quantity" type="number" min="0" step="1" [(ngModel)]="availableQuantity" required></label></div>
          <div class="form-grid"><label>Food category<select name="foodCategory" [(ngModel)]="foodCategory"><option value="BREAKFAST">Breakfast</option><option value="MEALS">Meals</option><option value="THALI">Thali</option><option value="SNACKS">Snacks</option><option value="DESSERTS">Desserts</option><option value="BAKERY">Bakery</option><option value="BEVERAGES">Beverages</option><option value="OTHER">Other</option></select></label><label>Dietary classification<select name="foodType" [(ngModel)]="foodType"><option value="UNSPECIFIED">Not specified</option><option value="VEGETARIAN">Vegetarian</option><option value="NON_VEGETARIAN">Non-vegetarian</option></select></label></div>
          <div class="form-grid"><label>Cuisine<input name="cuisine" [(ngModel)]="cuisine" maxlength="120" placeholder="For example, Bengali"></label><label>Ingredients<textarea name="ingredients" [(ngModel)]="ingredients" maxlength="2000"></textarea></label></div>
          <label>Allergen information<textarea name="allergens" [(ngModel)]="allergenInformation" maxlength="1000" placeholder="Enter only known information; leave blank if not specified"></textarea></label>
          <label>Pickup instructions<textarea name="pickup" [(ngModel)]="pickupInstructions" maxlength="1000"></textarea></label>
          <div class="form-grid"><label>Pickup available from<input name="pickupFrom" type="time" [(ngModel)]="pickupAvailableFrom"></label><label>Pickup available until<input name="pickupUntil" type="time" [(ngModel)]="pickupAvailableUntil"></label></div>
          <p class="hint">Orders support cash on pickup or Razorpay test mode; payment status is verified by the backend.</p>
          <button type="submit" [disabled]="saving() || listingForm.invalid">{{ saving() ? 'Saving…' : editingId() ? 'Save changes' : 'Create listing' }}</button>
        </form>
      }
      @if (loading()) { <p class="notice">Loading listings…</p> }
      @else if (listings().length === 0) { <section class="empty"><h2>No listings yet</h2><p>Create a listing to start sharing meals with neighbours.</p><button (click)="newListing()">Create your first listing</button></section> }
      @else { <section class="list">@for (listing of listings(); track listing.id) {
        <article><img *ngIf="listing.photoUrl" class="listing-photo" [src]="listing.photoUrl" [alt]="listing.title" loading="lazy"><div><div class="list-head"><h2>{{ listing.title }}</h2><span class="status" [class.inactive]="listing.status === 'INACTIVE'">{{ listing.status }}</span></div><p>{{ listing.description }}</p><small>{{ listing.pricePaise / 100 | currency:'INR' }} · {{ listing.availableQuantity }} available · {{listing.foodCategory||'OTHER'}} · {{listing.foodType==='UNSPECIFIED'?'Diet not specified':listing.foodType}} · Added {{ listing.createdAt | date:'mediumDate' }}</small></div>
          <div class="actions"><button type="button" class="plain" (click)="edit(listing)">Edit</button><button type="button" (click)="toggle(listing)">{{ listing.status === 'ACTIVE' ? 'Deactivate' : 'Publish' }}</button>@if (listing.status === 'INACTIVE') { <button type="button" class="plain" (click)="deleteListing(listing)" [disabled]="saving()">Delete unused</button> }</div>
          <button type="button" class="plain" (click)="editOptions(listing)">Food options</button>
          @if(customizationListing()===listing.id){<section class="options-editor"><h3>Food choices for {{listing.title}}</h3>@for(group of editingGroups();track group.id){<div class="saved-group"><strong>{{group.name}}</strong><span>{{group.required?'Required':'Optional'}} · {{group.allowsMultiple?'Multiple choices':'One choice'}}</span><small>@for(option of group.options;track option.id){ {{option.label}} (+{{option.priceAdjustmentPaise/100|currency:'INR'}}) } </small><button class="plain" type="button" (click)="removeGroup(group.id)">Remove group</button></div>}
            <label>Group name<input name="groupName" [(ngModel)]="groupName" maxlength="120" placeholder="Choose a size" /></label><div class="form-grid"><label><input type="checkbox" name="groupRequired" [(ngModel)]="groupRequired"/> Required</label><label><input type="checkbox" name="groupMultiple" [(ngModel)]="groupMultiple"/> Allow multiple choices</label></div>
            @for(option of optionDrafts;track $index){<div class="form-grid"><label>Option<input [name]="'option-'+$index" [(ngModel)]="option.label" maxlength="120" placeholder="Large" /></label><label>Added price (INR)<input [name]="'option-price-'+$index" type="number" min="0" step="0.01" [(ngModel)]="option.priceRupees" /></label></div>}
            <div class="actions"><button type="button" class="plain" (click)="addOptionDraft()">Add option</button><button type="button" class="plain" (click)="addCustomizationGroup()">Add group</button><button type="button" (click)="saveOptions(listing)" [disabled]="saving()">Save food options</button><button type="button" class="plain" (click)="customizationListing.set('')">Close</button></div>
          </section>}
        </article>
      }</section> }
    </main>
  `,
  styles: [`
    :host{display:block;min-height:100vh;background:var(--sc-page);color:var(--sc-ink)}.page{width:min(1480px,calc(100% - 48px));max-width:none;margin:auto;padding:26px}header,.title-row,.form-head,.list-head{display:flex;justify-content:space-between;align-items:center;gap:14px}header{margin-bottom:46px}.brand{font-weight:800;color:var(--sc-brand)}nav{display:flex;gap:18px}a{color:var(--sc-brand);text-decoration:none}.eyebrow{color:var(--sc-brand);font-size:.75rem;font-weight:700;letter-spacing:.1em;text-transform:uppercase}h1{font-size:3rem;margin:.2em 0}.lead,.list p{color:var(--sc-muted)}.title-row>button,.editor>button,.empty>button,.actions button:not(.plain){background:var(--sc-brand);color:white;border:0;border-radius:8px;padding:11px 15px;font-weight:700;cursor:pointer}.editor,.empty,.list article{background:var(--sc-surface);border:1px solid var(--sc-line);border-radius:16px;padding:22px;margin:17px 0}.editor{display:grid;gap:14px}.editor label{display:grid;gap:7px;font-weight:700}.editor input,.editor textarea{width:100%;box-sizing:border-box;padding:12px;border:1px solid var(--sc-line);border-radius:8px;font:inherit}.editor textarea{min-height:80px}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:14px}.form-head h2{margin:0}.plain{background:transparent;border:1px solid var(--sc-line);border-radius:8px;padding:9px 12px;color:var(--sc-brand);cursor:pointer}.hint,.list small{color:var(--sc-muted)}.list article{display:flex;justify-content:space-between;align-items:center;gap:20px;flex-wrap:wrap}.list h2{margin:.15em 0}.status{border-radius:20px;background:var(--sc-success-bg);color:var(--sc-community);padding:6px 9px;font-size:.72rem}.status.inactive{background:var(--sc-surface-soft);color:var(--sc-muted)}.actions{display:flex;gap:8px;white-space:nowrap}.options-editor{flex:1 0 100%;display:grid;gap:10px;padding:15px;border-radius:10px;background:var(--sc-page)}.options-editor label{display:grid;gap:5px;font-size:.8rem}.options-editor input:not([type=checkbox]){padding:9px;border:1px solid var(--sc-line);border-radius:7px;font:inherit}.saved-group{display:grid;gap:4px;padding:9px;border:1px solid var(--sc-line);border-radius:8px;background:var(--sc-surface)}.notice,.error,.success{padding:14px;border-radius:9px;background:var(--sc-surface)}.error{color:var(--sc-danger)}.success{color:var(--sc-community)}.empty{text-align:center}.empty button{margin-top:10px}@media(max-width:650px){header,.title-row{align-items:flex-start;flex-direction:column}.list article{align-items:flex-start;flex-direction:column}.form-grid{grid-template-columns:1fr}h1{font-size:2.4rem}}
  `],
})
/** Keeps available portions separate from quantities already reserved or fulfilled by Marketplace. */
export class ChefListingsPage {
  private readonly api = inject(ApiService);
  private readonly aiDrafts = inject(AiDraftService);
  readonly listings = signal<Listing[]>([]);
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly formVisible = signal(false);
  readonly editingId = signal('');
  readonly error = signal('');
  readonly message = signal('');
  readonly draftNotice = signal('');
  title = '';
  description = '';
  priceRupees: number | null = null;
  availableQuantity: number | null = 0;
  pickupInstructions = '';
  foodCategory: FoodCategory = 'OTHER';
  foodType: FoodType = 'UNSPECIFIED';
  cuisine = '';
  ingredients = '';
  allergenInformation = '';
  pickupAvailableFrom = '';
  pickupAvailableUntil = '';
  editingPhotoUrl: string | null = null;
  private photoFile: File | null = null;
  private photoChanged = false;
  readonly customizationListing=signal('');readonly editingGroups=signal<CustomizationGroup[]>([]);groupName='';groupRequired=false;groupMultiple=false;optionDrafts:{label:string;priceRupees:number}[]=[{label:'',priceRupees:0}];

  constructor() {
    const draft = this.aiDrafts.consumeDescription();
    if (draft) {
      this.resetForm();
      this.description = draft;
      this.formVisible.set(true);
      this.draftNotice.set('AI-assisted draft loaded. Review every detail and submit this form to save it.');
    }
    this.load();
  }

  load(): void {
    this.api.myListings().subscribe({
      next: listings => { this.listings.set(listings); this.loading.set(false); },
      error: () => { this.error.set('Listings could not be loaded.'); this.loading.set(false); },
    });
  }

  newListing(): void {
    this.resetForm();
    this.draftNotice.set('');
    this.formVisible.set(true);
  }

  edit(listing: Listing): void {
    this.editingId.set(listing.id);
    this.title = listing.title;
    this.description = listing.description;
    this.priceRupees = listing.pricePaise / 100;
    this.availableQuantity = listing.availableQuantity;
    this.pickupInstructions = listing.pickupInstructions || '';
    this.foodCategory = listing.foodCategory || 'OTHER';
    this.foodType = listing.foodType || 'UNSPECIFIED';
    this.cuisine = listing.cuisine || '';
    this.ingredients = listing.ingredients || '';
    this.allergenInformation = listing.allergenInformation || '';
    this.pickupAvailableFrom = listing.pickupAvailableFrom || '';
    this.pickupAvailableUntil = listing.pickupAvailableUntil || '';
    this.editingPhotoUrl = listing.photoUrl || null;
    this.photoFile = null;
    this.photoChanged = false;
    this.formVisible.set(true);
    this.error.set('');
  }

  save(): void {
    const pricePaise = Math.round(Number(this.priceRupees) * 100);
    const quantity = Number(this.availableQuantity);
    if (!Number.isFinite(pricePaise) || pricePaise < 1 || pricePaise > 2_147_483_647 || !Number.isInteger(quantity) || quantity < 0 || quantity > 2_147_483_647) {
      this.error.set('Enter a positive price and a whole-number quantity of zero or more.');
      return;
    }
    const input: ListingInput = {
      title: this.title.trim(),
      description: this.description.trim(),
      pricePaise,
      availableQuantity: quantity,
      pickupInstructions: this.pickupInstructions.trim(),
      foodCategory: this.foodCategory,
      foodType: this.foodType,
      cuisine: this.cuisine.trim() || null,
      ingredients: this.ingredients.trim() || null,
      allergenInformation: this.allergenInformation.trim() || null,
      pickupAvailableFrom: this.pickupAvailableFrom || null,
      pickupAvailableUntil: this.pickupAvailableUntil || null,
    };
    this.saving.set(true);
    this.error.set('');
    const request = this.editingId()
      ? this.api.updateListing(this.editingId(), input)
      : this.api.createListing(input);
    request.subscribe({
      next: listing => {
        if (this.photoChanged && (this.photoFile || this.editingPhotoUrl)) {
          const onPhotoSaved = (): void => this.finishSave('Listing and photo saved.');
          const onPhotoError = (): void => {
            this.saving.set(false);
            this.error.set('Listing details were saved, but its photo could not be updated. Edit the listing to retry.');
            this.load();
          };
          if (this.photoFile) this.api.uploadListingPhoto(listing.id, this.photoFile).subscribe({ next: onPhotoSaved, error: onPhotoError });
          else this.api.removeListingPhoto(listing.id).subscribe({ next: onPhotoSaved, error: onPhotoError });
        } else this.finishSave('Listing saved.');
      },
      error: response => {
        this.saving.set(false);
        this.error.set(response.status === 409
          ? 'Stock cannot be changed below portions reserved by active orders.'
          : 'Listing could not be saved. Check the fields and try again.');
      },
    });
  }

  /** Tracks an explicit picker action so leaving a photo untouched does not delete it. */
  selectFoodPhoto(file: File | null): void { this.photoFile = file; this.photoChanged = true; }

  private finishSave(message: string): void {
    this.saving.set(false);
    this.formVisible.set(false);
    this.message.set(message);
    this.photoFile = null;
    this.photoChanged = false;
    this.load();
  }

  toggle(listing: Listing): void {
    this.error.set('');
    this.api.setListingActive(listing.id, listing.status !== 'ACTIVE').subscribe({
      next: () => { this.message.set(listing.status === 'ACTIVE' ? 'Listing deactivated.' : 'Listing published.'); this.load(); },
      error: response => {
        this.error.set(response.status === 409 ? 'Add available portions before publishing.' : 'Listing status could not be changed.');
      },
    });
  }

  deleteListing(listing: Listing): void {
    if (!window.confirm(`Delete “${listing.title}”? Listings with order history are retained.`)) return;
    this.saving.set(true);
    this.error.set('');
    this.api.deleteListing(listing.id).subscribe({
      next: () => {
        this.saving.set(false);
        this.message.set('Unused listing deleted.');
        this.load();
      },
      error: response => {
        this.saving.set(false);
        this.error.set(response.status === 409
          ? 'This listing has order history and must remain available in your records.'
          : 'Listing could not be deleted.');
      },
    });
  }

  editOptions(listing:Listing):void{this.customizationListing.set(listing.id);this.error.set('');this.api.listingCustomizations(listing.id).subscribe({next:groups=>this.editingGroups.set(groups),error:()=>this.error.set('Food options could not be loaded.')});}
  addOptionDraft():void{if(this.optionDrafts.length<20)this.optionDrafts=[...this.optionDrafts,{label:'',priceRupees:0}];}
  addCustomizationGroup():void{const name=this.groupName.trim();const options=this.optionDrafts.filter(option=>option.label.trim()).map(option=>({id:crypto.randomUUID(),label:option.label.trim(),priceAdjustmentPaise:Math.round(Number(option.priceRupees)*100)}));if(!name||!options.length||options.some(option=>option.priceAdjustmentPaise<0||!Number.isSafeInteger(option.priceAdjustmentPaise))){this.error.set('Add a group name and valid options with non-negative prices.');return;}const max=this.groupMultiple?options.length:1;this.editingGroups.update(groups=>[...groups,{id:crypto.randomUUID(),name,required:this.groupRequired,minSelections:this.groupRequired?1:0,maxSelections:max,allowsMultiple:this.groupMultiple,options}]);this.groupName='';this.groupRequired=false;this.groupMultiple=false;this.optionDrafts=[{label:'',priceRupees:0}];this.error.set('');}
  removeGroup(id:string):void{this.editingGroups.update(groups=>groups.filter(group=>group.id!==id));}
  saveOptions(listing:Listing):void{const groups=this.editingGroups().map(group=>({name:group.name,required:group.required,minSelections:group.minSelections,maxSelections:group.maxSelections,allowsMultiple:group.allowsMultiple,options:group.options.map(option=>({label:option.label,priceAdjustmentPaise:option.priceAdjustmentPaise}))}));this.saving.set(true);this.api.updateListingCustomizations(listing.id,groups).subscribe({next:saved=>{this.saving.set(false);this.editingGroups.set(saved);this.message.set('Food options updated. Existing orders keep their saved choices and prices.');},error:()=>{this.saving.set(false);this.error.set('Food options could not be saved. Check group limits and try again.');}});}

  private resetForm(): void {
    this.editingId.set('');
    this.title = '';
    this.description = '';
    this.priceRupees = null;
    this.availableQuantity = 0;
    this.pickupInstructions = '';
    this.foodCategory = 'OTHER'; this.foodType = 'UNSPECIFIED'; this.cuisine = ''; this.ingredients = '';
    this.allergenInformation = ''; this.pickupAvailableFrom = ''; this.pickupAvailableUntil = '';
    this.editingPhotoUrl = null; this.photoFile = null; this.photoChanged = false;
    this.error.set('');
  }
}
