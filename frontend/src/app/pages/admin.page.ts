import { CommonModule } from '@angular/common';
import { Component, inject, signal, WritableSignal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import {
  AdminMembership,
  AdminUser,
  ApiService,
  FoodOrder,
  Listing,
  MembershipStatus,
  Complaint,
  RefundRecord,
  ChefSettlement,
  Chef,
  Society,
  AdminPayment,
  AdminAuditEvent,
  AdminReview,
  AiComplaintSummary,
  PickupOperation,
  ChatMessage,
} from '../services/api.service';
import { AdminAuthService } from '../services/admin-auth.service';
import { AdminShellComponent } from '../components/admin-shell.component';

@Component({
  standalone: true,
  imports: [CommonModule, FormsModule, AdminShellComponent],
  template: `
    <app-admin-shell title="Management">
      <div class="admin-page">
      <section class="intro">
        <p class="eyebrow">Operations centre</p>
        <h1 class="serif">Keep the neighbourhood table moving.</h1>
        <p>Review identity activity, membership status, listings and orders from one protected workspace.</p>
      </section>
      <div class="admin-filters"><label>Search management lists<input [(ngModel)]="query" (keydown.enter)="applyFilters()" type="search" placeholder="Name, email, order, complaint or reference"></label><label>Filter status<select [(ngModel)]="statusFilter"><option value="">All statuses</option>@for(status of availableStatuses;track status){<option [value]="status">{{statusLabel(status)}}</option>}</select></label><button class="small-button" (click)="applyFilters()">Apply filters</button></div>
      <nav class="admin-pagination" aria-label="Management list pages"><button class="small-button" (click)="goToPage(adminPage() - 1)" [disabled]="adminPage() === 0">Previous</button><span aria-live="polite">Page {{ adminPage() + 1 }} of {{ maxAdminPages() || 1 }} · 50 records per list · shared page number</span><button class="small-button" (click)="goToPage(adminPage() + 1)" [disabled]="adminPage() + 1 >= maxAdminPages()">Next</button></nav>

      <section class="stats" aria-label="Dashboard overview">
        @if (isIdentityAdmin()) {
          <article><span>{{ usersLoading() ? '…' : matchingCount('users') }}</span><small>Users matching filters</small></article>
          <article><span>{{ membershipsLoading() ? '…' : matchingCount('memberships') }}</span><small>Memberships matching filters</small></article>
        }
        <article><span>{{ listingsLoading() ? '…' : matchingCount('listings') }}</span><small>Listings matching filters</small></article>
        <article><span>{{ ordersLoading() ? '…' : matchingCount('orders') }}</span><small>Orders matching filters</small></article>
        <article><span>{{ complaintsLoading() ? '…' : matchingCount('complaints') }}</span><small>Complaints matching filters</small></article>
        <article><span>{{ paymentsLoading() ? '…' : matchingCount('payments') }}</span><small>Payments matching filters</small></article>
      </section>

      @if (actionError()) { <p class="error" role="alert">{{ actionError() }}</p> }

      @if (isIdentityAdmin()) {
        <section class="panel" aria-labelledby="users-heading">
          <div class="section-heading"><div><p class="eyebrow">Identity service</p><h2 id="users-heading">User management</h2></div><span class="section-count">{{ users().length }}</span></div>
          @if (usersLoading()) { <p class="notice" role="status">Loading registered users…</p> }
          @else if (usersError()) { <p class="error" role="alert">{{ usersError() }}</p> }
          @else if (users().length === 0) { <p class="empty">No registered users yet.</p> }
          @else {
            <div class="table-wrap">
              <table>
                <caption class="sr-only">Registered SocietyCrave users</caption>
                <thead><tr><th scope="col">Name</th><th scope="col">Email</th><th scope="col">Role</th></tr></thead>
                <tbody>
                  @for (user of visibleUsers(); track user.id) {
                    <tr>
                      <td data-label="Name">{{ user.displayName || 'Unnamed member' }}</td>
                      <td data-label="Email">{{ user.email }}</td>
                      <td data-label="Role">
                        <span>{{ roleLabel(user.role) }}</span>
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </section>

        <section class="panel" aria-labelledby="memberships-heading">
          <div class="section-heading"><div><p class="eyebrow">Identity service</p><h2 id="memberships-heading">Membership management</h2></div><span class="section-count">{{ memberships().length }}</span></div>
          @if (membershipsLoading()) { <p class="notice" role="status">Loading memberships…</p> }
          @else if (membershipsError()) { <p class="error" role="alert">{{ membershipsError() }}</p> }
          @else if (memberships().length === 0) { <p class="empty">No society memberships yet.</p> }
          @else {
            <div class="table-wrap">
              <table>
                <caption class="sr-only">Society memberships</caption>
                <thead><tr><th scope="col">Member</th><th scope="col">Society</th><th scope="col">Unit</th><th scope="col">Status</th></tr></thead>
                <tbody>
                  @for (membership of visibleMemberships(); track membership.id) {
                    <tr>
                      <td data-label="Member"><strong>{{ membership.userDisplayName || 'Unnamed member' }}</strong><small>{{ membership.userEmail }}</small></td>
                      <td data-label="Society"><strong>{{ membership.societyName }}</strong><small>{{ membership.locality }}, {{ membership.city }}</small></td>
                      <td data-label="Unit">{{ membership.unitNumber }}</td>
                      <td data-label="Status">
                        <label class="sr-only" [for]="'membership-' + membership.id">Status for {{ membership.userEmail }}</label>
                        <select [id]="'membership-' + membership.id" [value]="membership.status" (change)="changeMembershipStatus(membership, $event)" [disabled]="isBusy('membership:' + membership.id)">
                          @for (status of membershipStatuses; track status) { <option [value]="status">{{ statusLabel(status) }}</option> }
                        </select>
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </section>
        <section class="panel"><div class="section-heading"><div><p class="eyebrow">Identity service</p><h2>Society directory</h2></div><span class="section-count">{{ societies().length }}</span></div>
          @if(societiesLoading()){<p class="notice">Loading societies…</p>}@else if(!societies().length){<p class="empty">No societies found.</p>}
          @for(society of visibleSocieties();track society.id){<article class="panel"><strong>{{society.name}}</strong> · {{society.locality}}, {{society.city}} · {{society.pinCode}}<p>Source {{society.source||'UNKNOWN'}} · {{society.verificationStatus||society.state||'UNVERIFIED'}} · {{society.residentialClassification||'not classified'}}</p>@if(society.id){<button class="small-button" (click)="checkSocietyDuplicates(society)">Check nearby duplicates</button>}@if(duplicateLoading()===society.id){<p class="notice">Checking nearby records…</p>}@for(candidate of duplicateCandidates()[society.id||'']||[];track candidate.id){<p class="privacy-note">Possible match: {{candidate.name}} · {{candidate.locality}}, {{candidate.city}} · {{candidate.distanceKm|number:'1.1-1'}} km</p>}@if(duplicateCandidates()[society.id||'']?.length===0){<p class="privacy-note">No nearby name matches were found.</p>}@if(society.source==='MANUAL'&&society.verificationStatus==='MANUAL_SUBMITTED'){<button class="small-button" [disabled]="isBusy('society:'+society.id)" (click)="moderateSociety(society,true)">Approve record</button> <button class="small-button" [disabled]="isBusy('society:'+society.id)" (click)="moderateSociety(society,false)">Reject record</button>}</article>}
        </section>
        <section class="panel"><div class="section-heading"><div><p class="eyebrow">Security history</p><h2>Identity admin actions</h2></div><span class="section-count">{{ identityAudit().length }}</span></div>
          @if(identityAuditLoading()){<p class="notice">Loading admin history…</p>}@else if(!identityAudit().length){<p class="empty">No identity admin actions recorded.</p>}
          @for(item of identityAudit();track item.id){<p>{{item.action}} · {{item.targetType}} {{item.targetId}} · {{item.detail}} · {{item.createdAt | date:'medium'}}</p>}
        </section>
      }

      @if (canManageMarketplace()) {
        <section class="panel"><div class="section-heading"><div><p class="eyebrow">Marketplace safety</p><h2>Review moderation</h2></div><span class="section-count">{{ adminReviews().length }}</span></div>
          @if(reviewsLoading()){<p class="notice">Loading reviews…</p>}@else if(reviewError()){<p class="error" role="alert">{{reviewError()}}</p>}@else if(!adminReviews().length){<p class="empty">No reviews require moderation.</p>}
          @for(review of adminReviews();track review.id){<article class="panel"><strong>{{review.rating}} / 5 · {{review.listingTitle}} · {{review.chefName}}</strong><p>{{review.body||'No written comment'}}</p><small>{{review.status}} · {{review.createdAt|date:'medium'}}</small>@if(review.status==='VISIBLE'){<button class="small-button" (click)="moderateReview(review,false)">Hide review</button>}@else{<button class="small-button" (click)="moderateReview(review,true)">Restore review</button>}</article>}
          <button class="small-button" (click)="loadReviews(reviewPage()-1)" [disabled]="reviewPage()===0">Previous reviews</button> <button class="small-button" (click)="loadReviews(reviewPage()+1)" [disabled]="(reviewPage()+1)*50>=reviewTotal()">Next reviews</button>
        </section>
        <section class="panel"><div class="section-heading"><div><p class="eyebrow">Pickup integrity</p><h2>Pickup verification operations</h2></div><span class="section-count">{{ pickupOperations().length }}</span></div>
          <p class="privacy-note">Operational state only. One-time codes and keyed verification values are never exposed.</p>
          @if(pickupLoading()){<p class="notice">Loading pickup records…</p>}@else if(pickupError()){<p class="error" role="alert">{{pickupError()}}</p>}@else if(!pickupOperations().length){<p class="empty">No pickup verification records yet.</p>}
          @for(item of pickupOperations();track item.orderId){<p>Order {{item.orderId}} · {{statusLabel(item.orderStatus)}} · attempts {{item.attempts}} · generations {{item.generation}} · expires {{item.expiresAt|date:'short'}} · @if(item.verifiedAt){verified {{item.verifiedAt|date:'short'}}}@else{not verified}</p>}
          <button class="small-button" (click)="loadPickupOperations(pickupPage()-1)" [disabled]="pickupPage()===0">Previous</button> <button class="small-button" (click)="loadPickupOperations(pickupPage()+1)" [disabled]="(pickupPage()+1)*50>=pickupTotal()">Next</button>
        </section>
        <section class="panel"><div class="section-heading"><div><p class="eyebrow">Marketplace service</p><h2>Chef directory</h2></div><span class="section-count">{{ chefs().length }}</span></div>
          @if(chefsLoading()){<p class="notice">Loading chefs…</p>}@else if(!chefs().length){<p class="empty">No chef profiles yet.</p>}
          @for(chef of visibleChefs();track chef.id){<p><strong>{{chef.displayName}}</strong> · {{chef.cuisineSpecialties}} · {{chef.societyId}}</p>}
        </section>
        <section class="panel" aria-labelledby="listings-heading">
          <div class="section-heading"><div><p class="eyebrow">Marketplace service</p><h2 id="listings-heading">Listing management</h2></div><span class="section-count">{{ listings().length }}</span></div>
          @if (listingsLoading()) { <p class="notice" role="status">Loading marketplace listings…</p> }
          @else if (listingsError()) { <p class="error" role="alert">{{ listingsError() }}</p> }
          @else if (listings().length === 0) { <p class="empty">No marketplace listings yet.</p> }
          @else {
            <div class="table-wrap">
              <table>
                <caption class="sr-only">Marketplace listings</caption>
                <thead><tr><th scope="col">Listing</th><th scope="col">Chef</th><th scope="col">Price</th><th scope="col">Stock</th><th scope="col">Status</th><th scope="col">Action</th></tr></thead>
                <tbody>
                  @for (listing of visibleListings(); track listing.id) {
                    <tr>
                      <td data-label="Listing"><strong>{{ listing.title }}</strong><small>{{ listing.description }}</small></td>
                      <td data-label="Chef">{{ listing.chefName }}</td>
                      <td data-label="Price">{{ listing.pricePaise / 100 | currency:'INR' }}</td>
                      <td data-label="Stock">{{ listing.availableQuantity }}</td>
                      <td data-label="Status"><span class="status" [class.inactive]="listing.status === 'INACTIVE'">{{ statusLabel(listing.status) }}</span></td>
                      <td data-label="Action"><button type="button" class="small-button" (click)="deactivateListing(listing)" [disabled]="listing.status === 'INACTIVE' || isBusy('listing:' + listing.id)">{{ listing.status === 'ACTIVE' ? (isBusy('listing:' + listing.id) ? 'Deactivating…' : 'Deactivate') : 'Deactivated' }}</button></td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </section>

        <section class="panel" aria-labelledby="orders-heading">
          <div class="section-heading"><div><p class="eyebrow">Marketplace service</p><h2 id="orders-heading">Order overview</h2></div><span class="section-count">{{ orders().length }}</span></div>
          @if (ordersLoading()) { <p class="notice" role="status">Loading orders…</p> }
          @else if (ordersError()) { <p class="error" role="alert">{{ ordersError() }}</p> }
          @else if (orders().length === 0) { <p class="empty">No orders yet.</p> }
          @else {
            <div class="table-wrap">
              <table>
                <caption class="sr-only">Marketplace orders</caption>
                <thead><tr><th scope="col">Order</th><th scope="col">Chef</th><th scope="col">Qty</th><th scope="col">Total</th><th scope="col">Status</th><th scope="col">Payment</th><th scope="col">Placed</th></tr></thead>
                <tbody>
                  @for (order of visibleOrders(); track order.id) {
                    <tr>
                      <td data-label="Order">{{ order.title }}</td>
                      <td data-label="Chef">{{ order.chefName }}</td>
                      <td data-label="Qty">{{ order.quantity }}</td>
                      <td data-label="Total">{{ order.unitPricePaise * order.quantity / 100 | currency:'INR' }}</td>
                      <td data-label="Status"><span class="status">{{ statusLabel(order.status) }}</span></td>
                      <td data-label="Payment">{{ paymentLabel(order) }}</td>
                      <td data-label="Placed">{{ order.createdAt | date:'mediumDate' }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
            <p class="privacy-note">Payment credentials and provider secrets are never shown here.</p>
          }
        </section>
        <section class="panel"><div class="section-heading"><div><p class="eyebrow">Support</p><h2>Complaints</h2></div><span class="section-count">{{ complaints().length }}</span></div>
          @if (complaintsLoading()) { <p class="notice">Loading complaints…</p> } @else if (complaintsError()) { <p class="error" role="alert">{{ complaintsError() }}</p> } @else if (!complaints().length) { <p class="empty">No complaints are open.</p> }
          @for (item of visibleComplaints(); track item.id) { <article class="panel"><strong>{{ item.reference }} · {{ statusLabel(item.status) }}</strong><p>{{ item.category }} · {{ item.description }}</p><small>{{ item.orderId || 'No order linked' }} · {{ item.createdAt | date:'medium' }}</small>@for(change of item.history;track change.createdAt){<p class="privacy-note">{{change.fromStatus || 'NEW'}} → {{change.toStatus}} · {{change.note}} · {{change.createdAt | date:'short'}}</p>}<p><button class="small-button" (click)="advanceComplaint(item)">Update status / response</button><button class="small-button" (click)="summarizeComplaint(item)" [disabled]="aiSummaryLoading() === item.id">{{ aiSummaryLoading() === item.id ? 'Preparing summary…' : 'Prepare AI review summary' }}</button>@if(item.orderId){ <button class="small-button" (click)="inspectComplaintChat(item)">Inspect order chat</button> }</p>@if(aiSummaryError() && aiSummaryError().startsWith(item.id + ':')){<p class="error" role="alert">{{aiSummaryError().slice(item.id.length + 1)}}</p>}@if(aiSummary()[item.id];as summary){<aside class="privacy-note" aria-label="AI complaint summary"><strong>AI suggestion · {{summary.suggestedPriority}} priority · {{summary.category}}</strong><p>{{summary.summary}}</p><p>Suggested next step: {{summary.suggestedNextAction}}</p><small>{{summary.source}} · {{summary.reviewNotice}}</small></aside>}@if(inspectedComplaintId()===item.id){<div class="privacy-note"><strong>Complaint-linked chat · access is audited</strong>@if(chatInspectLoading()){<p>Loading messages…</p>}@else if(!inspectedMessages().length){<p>No order messages are available.</p>}@for(message of inspectedMessages();track message.id){<p>{{message.createdAt|date:'short'}} · {{message.senderUserId}}: {{message.body}}</p>}<button class="small-button" (click)="inspectedComplaintId.set('')">Close inspection</button></div>}</article> }
        </section>
        <section class="panel"><div class="section-heading"><div><p class="eyebrow">Chef accounting</p><h2>Manual settlements</h2></div><span class="section-count">{{ settlements().length }}</span></div>
          <p class="privacy-note">Recording a settlement documents an external transfer; it does not send money.</p>
          @if (settlementsLoading()) { <p class="notice">Loading settlement records…</p> } @else if (!settlements().length) { <p class="empty">No manual settlements have been recorded.</p> }
          @for (item of visibleSettlements(); track item.id) { <p>{{ item.chefUserId }} · {{ item.amountPaise / 100 | currency:'INR' }} · {{ item.externalReference }} · {{ item.recordedAt | date:'mediumDate' }}</p> }
          <h3>Eligible completed orders</h3>@for (order of eligibleOrders(); track order.id) { <p>{{ order.title }} · {{ order.chefName }} · {{ order.unitPricePaise * order.quantity / 100 | currency:'INR' }} <button class="small-button" (click)="recordSettlement(order)">Record manual settlement</button></p> }
        </section>
        <section class="panel"><div class="section-heading"><div><p class="eyebrow">Payments</p><h2>Refund oversight</h2></div><span class="section-count">{{ refunds().length }}</span></div>
          @if (refundsLoading()) { <p class="notice">Loading refunds…</p> } @else if (!refunds().length) { <p class="empty">No refund requests recorded.</p> }
          @for (item of visibleRefunds(); track item.id) { <p>{{ item.orderId }} · {{ item.amountPaise / 100 | currency:'INR' }} · {{ statusLabel(item.status) }} · {{ item.reason }} @if(item.status === 'SUBMISSION_UNKNOWN' || item.status === 'REQUESTED'){<button class="small-button" (click)="retryRefund(item)">Retry with same provider key</button>}</p> }
          @for (order of refundableOrders(); track order.id) { <p>Cancelled order {{ order.id }} · {{ order.unitPricePaise * order.quantity / 100 | currency:'INR' }} <button class="small-button" (click)="requestRefund(order)">Request refund</button></p> }
          @for (order of cancellationChargeOrders(); track order.id) { <p>Cancellation charge {{ (order.cancellationChargePaise || 0)/100 | currency:'INR' }} · {{order.paymentMethod==='CASH_ON_PICKUP'?'uncollected cash assessment':'captured online amount'}} · order {{order.id}} <button class="small-button" (click)="waiveCancellationCharge(order)">Waive charge</button></p> }
        </section>
        <section class="panel"><div class="section-heading"><div><p class="eyebrow">Payments</p><h2>Payment monitoring</h2></div><span class="section-count">{{ payments().length }}</span></div>
          @if(paymentsLoading()){<p class="notice">Loading payments…</p>}@else if(!payments().length){<p class="empty">No payment records yet.</p>}
          @for(item of visiblePayments();track item.paymentId){<p>{{item.provider}} · {{item.amountPaise / 100 | currency:'INR'}} · {{statusLabel(item.status)}} · order {{item.orderId}} · @if(item.signatureVerified){signature verified}@else{not applicable} · {{item.createdAt | date:'medium'}}</p>}
        </section>
        <section class="panel"><div class="section-heading"><div><p class="eyebrow">Security history</p><h2>Marketplace admin actions</h2></div><span class="section-count">{{ marketplaceAudit().length }}</span></div>
          @if(marketplaceAuditLoading()){<p class="notice">Loading admin history…</p>}@else if(!marketplaceAudit().length){<p class="empty">No marketplace admin actions recorded.</p>}
          @for(item of marketplaceAudit();track item.id){<p>{{item.action}} · {{item.targetType}} {{item.targetId}} · {{item.detail}} · {{item.createdAt | date:'medium'}}</p>}
        </section>
      }
      </div>
    </app-admin-shell>
  `,
  styles: [],
})
/** Loads role-appropriate operational views and confirms sensitive administrative writes. */
export class AdminPage {
  private readonly api = inject(ApiService);
  private readonly route = inject(ActivatedRoute);
  readonly auth = inject(AdminAuthService);

  readonly membershipStatuses: MembershipStatus[] = ['ACTIVE', 'PENDING', 'REJECTED'];
  readonly users = signal<AdminUser[]>([]);
  readonly memberships = signal<AdminMembership[]>([]);
  readonly listings = signal<Listing[]>([]);
  readonly orders = signal<FoodOrder[]>([]);
  readonly usersLoading = signal(false);
  readonly membershipsLoading = signal(false);
  readonly listingsLoading = signal(false);
  readonly ordersLoading = signal(false);
  readonly usersError = signal('');
  readonly membershipsError = signal('');
  readonly listingsError = signal('');
  readonly ordersError = signal('');
  readonly actionError = signal('');
  readonly busyAction = signal('');
  readonly complaints = signal<Complaint[]>([]);
  readonly settlements = signal<ChefSettlement[]>([]);
  readonly refunds = signal<RefundRecord[]>([]);
  readonly complaintsLoading = signal(false);
  readonly settlementsLoading = signal(false);
  readonly refundsLoading = signal(false);
  readonly complaintsError = signal('');
  readonly societies=signal<Society[]>([]); readonly chefs=signal<Chef[]>([]);
  readonly payments=signal<AdminPayment[]>([]); readonly identityAudit=signal<AdminAuditEvent[]>([]); readonly marketplaceAudit=signal<AdminAuditEvent[]>([]);
  readonly adminReviews=signal<AdminReview[]>([]); readonly reviewPage=signal(0); readonly reviewTotal=signal(0); readonly reviewsLoading=signal(false); readonly reviewError=signal('');
  readonly duplicateCandidates=signal<Record<string,Society[]>>({}); readonly duplicateLoading=signal('');
  readonly pickupOperations=signal<PickupOperation[]>([]); readonly pickupPage=signal(0); readonly pickupTotal=signal(0); readonly pickupLoading=signal(false); readonly pickupError=signal('');
  readonly inspectedComplaintId=signal(''); readonly inspectedMessages=signal<ChatMessage[]>([]); readonly chatInspectLoading=signal(false);
  readonly aiSummary=signal<Record<string,AiComplaintSummary>>({}); readonly aiSummaryLoading=signal(''); readonly aiSummaryError=signal('');
  readonly societiesLoading=signal(false); readonly chefsLoading=signal(false);
  readonly paymentsLoading=signal(false); readonly identityAuditLoading=signal(false); readonly marketplaceAuditLoading=signal(false);
  readonly adminPage = signal(0);
  readonly pageSummaries = signal<Record<string, { totalElements: number; totalPages: number }>>({});
  query='';
  statusFilter='';
  readonly availableStatuses=['ACTIVE','INACTIVE','PENDING','REJECTED','PLACED','ACCEPTED','PREPARING','READY_FOR_PICKUP','FULFILLED','CANCELLED','UNPAID','PAID','COLLECTED','FAILED','OPEN','IN_PROGRESS','RESOLVED','CLOSED','CREATED','AUTHORIZED','CAPTURED','REQUESTED','PROCESSED','SUBMISSION_UNKNOWN'];

  constructor() {
    if (this.isIdentityAdmin()) this.loadIdentity();
    if (this.canManageMarketplace()) this.loadMarketplace();
    this.route.queryParamMap.subscribe(params => {
      const query = params.get('q');
      if (query) { this.query = query; this.applyFilters(); }
    });
  }

  maxAdminPages(): number { return Math.max(0, ...Object.values(this.pageSummaries()).map(page => page.totalPages)); }
  matchingCount(key: string): number { return this.pageSummaries()[key]?.totalElements ?? 0; }

  applyFilters(): void {
    this.adminPage.set(0);
    this.pageSummaries.set({});
    if (this.isIdentityAdmin()) this.loadIdentity();
    if (this.canManageMarketplace()) this.loadMarketplace();
  }

  goToPage(page: number): void {
    if (page < 0 || page >= this.maxAdminPages()) return;
    this.adminPage.set(page);
    if (this.isIdentityAdmin()) this.loadIdentity();
    if (this.canManageMarketplace()) this.loadMarketplace();
  }

  isIdentityAdmin(): boolean { return this.auth.currentAdmin()?.role === 'ADMIN'; }

  canManageMarketplace(): boolean {
    const role = this.auth.currentAdmin()?.role;
    return role === 'ADMIN' || role === 'MARKETPLACE_ADMIN';
  }

  activeMembershipCount(): number {
    return this.memberships().filter(membership => membership.status === 'ACTIVE').length;
  }
  openComplaintCount(): number { return this.complaints().filter(item => item.status === 'OPEN' || item.status === 'IN_PROGRESS').length; }
  capturedPaymentCount(): number { return this.payments().filter(payment => payment.status === 'CAPTURED').length; }
  private searchMatch(text: string, status?: string): boolean {
    const queryMatch = !this.query.trim() || text.toLowerCase().includes(this.query.trim().toLowerCase());
    return queryMatch && (!this.statusFilter || status === this.statusFilter);
  }
  visibleUsers(): AdminUser[] { return this.users().filter(x => this.searchMatch(`${x.displayName || ''} ${x.email} ${x.role}`, x.role)); }
  visibleMemberships(): AdminMembership[] { return this.memberships().filter(x => this.searchMatch(`${x.userEmail} ${x.userDisplayName || ''} ${x.societyName} ${x.locality} ${x.city} ${x.unitNumber}`, x.status)); }
  visibleSocieties(): Society[] { return this.societies().filter(x => this.searchMatch(`${x.name} ${x.locality} ${x.city} ${x.pinCode}`)); }
  visibleChefs(): Chef[] { return this.chefs().filter(x => this.searchMatch(`${x.displayName} ${x.cuisineSpecialties} ${x.societyId}`)); }
  visibleListings(): Listing[] { return this.listings().filter(x => this.searchMatch(`${x.title} ${x.description} ${x.chefName} ${x.status}`, x.status)); }
  visibleOrders(): FoodOrder[] { return this.orders().filter(x => this.searchMatch(`${x.title} ${x.chefName} ${x.id} ${x.status} ${x.paymentStatus || ''}`, x.status)); }
  visibleComplaints(): Complaint[] { return this.complaints().filter(x => this.searchMatch(`${x.reference} ${x.category} ${x.description} ${x.orderId || ''} ${x.status}`, x.status)); }
  visibleSettlements(): ChefSettlement[] { return this.settlements().filter(x => this.searchMatch(`${x.chefUserId} ${x.externalReference} ${x.orderId}`)); }
  visibleRefunds(): RefundRecord[] { return this.refunds().filter(x => this.searchMatch(`${x.orderId} ${x.reason} ${x.status}`, x.status)); }
  visiblePayments(): AdminPayment[] { return this.payments().filter(x => this.searchMatch(`${x.provider} ${x.orderId} ${x.paymentId} ${x.status}`, x.status)); }

  roleLabel(role: string): string {
    if (role === 'ADMIN' || role === 'MARKETPLACE_ADMIN') return 'Legacy customer role flag (no admin access)';
    return role.replaceAll('_', ' ');
  }
  statusLabel(status: string): string { return status.replaceAll('_', ' '); }

  paymentLabel(order: FoodOrder): string {
    if (order.paymentMethod === 'RAZORPAY') return `Razorpay · ${this.statusLabel(order.paymentStatus || 'PENDING')}`;
    return order.paymentStatus === 'COLLECTED' ? 'Cash collected' : 'Cash on pickup';
  }

  isBusy(action: string): boolean { return this.busyAction() === action; }

  summarizeComplaint(item: Complaint): void {
    if (this.aiSummaryLoading()) return;
    this.aiSummaryLoading.set(item.id);
    this.aiSummaryError.set('');
    this.api.aiComplaintSummary(item.id).subscribe({
      next: summary => this.aiSummary.update(current => ({ ...current, [item.id]: summary })),
      error: () => this.aiSummaryError.set(`${item.id}: Summary unavailable. Review the complaint directly; no case action was taken.`),
      complete: () => this.aiSummaryLoading.set(''),
    });
  }

  changeMembershipStatus(membership: AdminMembership, event: Event): void {
    const select = event.target as HTMLSelectElement;
    const status = select.value as MembershipStatus;
    if (!this.membershipStatuses.includes(status) || status === membership.status) {
      select.value = membership.status;
      return;
    }
    if (!this.confirm(`Change the membership for ${membership.userEmail} to ${this.statusLabel(status)}?`)) {
      select.value = membership.status;
      return;
    }
    const action = `membership:${membership.id}`;
    this.busyAction.set(action);
    this.actionError.set('');
    this.api.updateAdminMembershipStatus(membership.id, status).subscribe({
      next: updated => {
        this.memberships.update(items => items.map(item => item.id === updated.id ? updated : item));
        this.busyAction.set('');
      },
      error: () => {
        select.value = membership.status;
        this.actionError.set('The membership status could not be changed. Refresh and try again.');
        this.busyAction.set('');
      },
    });
  }

  deactivateListing(listing: Listing): void {
    if (listing.status === 'INACTIVE') return;
    if (!this.confirm(`Deactivate “${listing.title}”? Residents will no longer see it in the marketplace.`)) return;
    const action = `listing:${listing.id}`;
    this.busyAction.set(action);
    this.actionError.set('');
    this.api.deactivateAdminListing(listing.id).subscribe({
      next: updated => {
        this.listings.update(items => items.map(item => item.id === updated.id ? updated : item));
        this.busyAction.set('');
      },
      error: () => {
        this.actionError.set('The listing could not be deactivated. Refresh and try again.');
        this.busyAction.set('');
      },
    });
  }

  moderateSociety(society:Society,approved:boolean):void {
    const verb=approved?'approve':'reject';
    if(!society.id||!this.confirm(`${verb[0].toUpperCase()+verb.slice(1)} the manually submitted society “${society.name}”? This records a moderation decision; it does not verify any resident's address.`))return;
    const key=`society:${society.id}`;this.busyAction.set(key);
    this.api.moderateManualSociety(society.id,approved).subscribe({next:value=>{this.societies.update(rows=>rows.map(row=>row.id===value.id?value:row));this.busyAction.set('');},error:()=>{this.actionError.set('Society moderation failed. Refresh and inspect the audit trail before retrying.');this.busyAction.set('');}});
  }

  checkSocietyDuplicates(society:Society):void { if(!society.id)return;this.duplicateLoading.set(society.id);this.api.adminSocietyDuplicates(society.id).subscribe({next:rows=>this.duplicateCandidates.update(current=>({...current,[society.id!]:rows})),error:()=>this.actionError.set('Nearby duplicate candidates could not be loaded.'),complete:()=>this.duplicateLoading.set('')}); }

  loadReviews(page:number):void { if(page<0)return;this.reviewsLoading.set(true);this.reviewError.set('');this.api.adminReviews(page).subscribe({next:value=>{this.reviewPage.set(value.page);this.reviewTotal.set(value.totalElements);this.adminReviews.set(value.items);},error:()=>this.reviewError.set('Review moderation records could not be loaded.'),complete:()=>this.reviewsLoading.set(false)}); }
  moderateReview(review:AdminReview,visible:boolean):void { if(!this.confirm(`${visible?'Restore':'Hide'} review for “${review.listingTitle}”?`))return;this.api.moderateReview(review.id,visible).subscribe({next:()=>this.loadReviews(this.reviewPage()),error:()=>this.reviewError.set('Review moderation failed; refresh before retrying.')}); }
  loadPickupOperations(page:number):void { if(page<0)return;this.pickupLoading.set(true);this.pickupError.set('');this.api.pickupOperations(page).subscribe({next:value=>{this.pickupPage.set(value.page);this.pickupTotal.set(value.totalElements);this.pickupOperations.set(value.items);},error:()=>this.pickupError.set('Pickup diagnostics could not be loaded.'),complete:()=>this.pickupLoading.set(false)}); }
  inspectComplaintChat(item:Complaint):void { if(!item.orderId||!this.confirm(`Inspect private order messages for ${item.reference}? This access will be recorded in the admin audit trail.`))return;this.inspectedComplaintId.set(item.id);this.inspectedMessages.set([]);this.chatInspectLoading.set(true);this.api.inspectComplaintMessages(item.id).subscribe({next:page=>this.inspectedMessages.set(page.items),error:()=>this.actionError.set('Complaint chat is unavailable or could not be authorized.'),complete:()=>this.chatInspectLoading.set(false)}); }

  private loadIdentity(): void {
    this.loadPage('users', '/api/admin/identity/users', this.users, this.usersLoading, this.usersError, [], {
      role: ['RESIDENT','ADMIN','MARKETPLACE_ADMIN'].includes(this.statusFilter) ? this.statusFilter : '',
    });
    this.loadPage('memberships', '/api/admin/identity/memberships', this.memberships, this.membershipsLoading,
      this.membershipsError, ['ACTIVE','PENDING','REJECTED']);
    this.loadPage('societies', '/api/admin/identity/societies', this.societies, this.societiesLoading, this.actionError);
    this.identityAuditLoading.set(true);this.api.adminIdentityAudit().subscribe({next:value=>this.identityAudit.set(value),error:()=>this.actionError.set('Identity admin history could not be loaded.'),complete:()=>this.identityAuditLoading.set(false)});
  }

  private loadMarketplace(): void {
    this.loadPage('listings', '/api/admin/marketplace/listings', this.listings, this.listingsLoading, this.listingsError,
      ['ACTIVE','INACTIVE']);
    this.loadPage('orders', '/api/admin/marketplace/orders', this.orders, this.ordersLoading, this.ordersError,
      ['PLACED','ACCEPTED','PREPARING','READY_FOR_PICKUP','FULFILLED','CANCELLED'], {
        paymentStatus: ['UNPAID','PENDING','PAID','COLLECTED','FAILED'].includes(this.statusFilter) ? this.statusFilter : '',
      });
    this.loadPage('chefs', '/api/admin/marketplace/chefs', this.chefs, this.chefsLoading, this.actionError);
    this.paymentsLoading.set(true); this.marketplaceAuditLoading.set(true);
    this.loadPage('payments', '/api/admin/marketplace/payments', this.payments, this.paymentsLoading, this.actionError,
      ['CREATED','AUTHORIZED','CAPTURED','FAILED','COLLECTED','CANCELLED']);
    this.api.adminMarketplaceAudit().subscribe({next:value=>this.marketplaceAudit.set(value),error:()=>this.actionError.set('Marketplace admin history could not be loaded.'),complete:()=>this.marketplaceAuditLoading.set(false)});
    this.loadPage('complaints', '/api/admin/marketplace/complaints', this.complaints, this.complaintsLoading,
      this.complaintsError, ['OPEN','IN_PROGRESS','RESOLVED','CLOSED']);
    this.loadPage('settlements', '/api/admin/marketplace/settlements', this.settlements, this.settlementsLoading, this.actionError);
    this.loadPage('refunds', '/api/admin/marketplace/refunds', this.refunds, this.refundsLoading, this.actionError,
      ['REQUESTED','PENDING','PROCESSED','FAILED','SUBMISSION_UNKNOWN']);
    this.loadReviews(0); this.loadPickupOperations(0);
  }

  private loadPage<T>(key: string, path: string, target: WritableSignal<T[]>, loading: WritableSignal<boolean>,
      error: WritableSignal<string>, supportedStatuses: string[] = [], extraFilters: Record<string, string> = {}): void {
    loading.set(true);
    error.set('');
    const filters = { ...extraFilters };
    if (supportedStatuses.includes(this.statusFilter)) filters['status'] = this.statusFilter;
    this.api.adminPage<T>(path, this.adminPage(), this.query, filters).subscribe({
      next: result => {
        target.set(result.items);
        this.pageSummaries.update(current => ({ ...current,
          [key]: { totalElements: result.totalElements, totalPages: result.totalPages },
        }));
      },
      error: () => { error.set('This management list could not be loaded.'); loading.set(false); },
      complete: () => loading.set(false),
    });
  }

  eligibleOrders(): FoodOrder[] { return this.orders().filter(o=>o.status==='FULFILLED' && ['PAID','COLLECTED'].includes(o.paymentStatus||'')); }
  refundableOrders(): FoodOrder[] { return this.orders().filter(o=>o.status==='CANCELLED' && o.paymentMethod==='RAZORPAY' && o.paymentStatus==='PAID' && !this.refunds().some(r=>r.orderId===o.id && r.status!=='FAILED')); }
  cancellationChargeOrders():FoodOrder[]{return this.orders().filter(order=>order.status==='CANCELLED'&&(order.cancellationChargePaise||0)>0&&!order.cancellationWaivedAt);}
  /** Requests a reasoned backend waiver and confirms that Razorpay refund recovery is queued where applicable. */
  waiveCancellationCharge(order:FoodOrder):void{const reason=window.prompt('Reason for waiving the cancellation charge:');if(!reason?.trim())return;if(!this.confirm(`Waive ${((order.cancellationChargePaise||0)/100).toFixed(2)} INR for order ${order.id}?`))return;this.api.waiveCancellationCharge(order.id,reason.trim()).subscribe({next:result=>{this.actionError.set(result.paymentMethod==='RAZORPAY'?'Charge waived. The additional Razorpay refund is being submitted/reconciled.':'Cash assessment waived; no payment was collected.');this.loadMarketplace();this.api.adminRefunds().subscribe({next:items=>this.refunds.set(items)});},error:()=>this.actionError.set('The cancellation charge could not be waived. Refresh the order and inspect refund history before retrying.')});}
  requestRefund(order: FoodOrder): void {
    const entered=window.prompt('Refund amount in rupees (full or partial):');if(!entered)return;
    const amountPaise=Math.round(Number(entered)*100);if(!Number.isSafeInteger(amountPaise)||amountPaise<1){this.actionError.set('Enter a valid positive refund amount.');return;}
    const reason=window.prompt('Reason for refund:');if(!reason?.trim())return;
    if(!this.confirm(`Request a ${entered} INR refund for order ${order.id}?`))return;
    this.api.requestAdminRefund({orderId:order.id,amountPaise,reason:reason.trim(),idempotencyKey:`admin-${crypto.randomUUID()}`}).subscribe({next:item=>this.refunds.update(items=>[item,...items]),error:()=>{this.api.adminRefunds().subscribe({next:items=>this.refunds.set(items)});this.actionError.set('Refund request could not be confirmed; the stored request is being reloaded for safe recovery.');}});
  }
  retryRefund(refund: RefundRecord): void {
    if(!this.confirm(`Retry refund ${refund.id} using its original idempotency key?`))return;
    this.api.retryAdminRefund(refund.id).subscribe({next:item=>this.refunds.update(items=>items.map(x=>x.id===item.id?item:x)),error:()=>this.actionError.set('Refund retry could not be confirmed. Inspect provider status before further action.')});
  }
  advanceComplaint(item: Complaint): void {
    const status: Complaint['status']=item.status==='OPEN'?'IN_PROGRESS':item.status==='IN_PROGRESS'?'RESOLVED':item.status==='RESOLVED'?'CLOSED':item.status;
    if(status===item.status)return;
    const note=window.prompt(`Response note for ${item.reference}:`);if(!note?.trim())return;
    if(!this.confirm(`Move ${item.reference} to ${this.statusLabel(status)}?`))return;
    this.api.updateAdminComplaint(item.id,status,note.trim()).subscribe({next:updated=>this.complaints.update(items=>items.map(x=>x.id===updated.id?updated:x)),error:()=>this.actionError.set('Complaint update failed; refresh and retry.')});
  }
  recordSettlement(order: FoodOrder): void {
    const externalReference=window.prompt('External transfer reference (no transfer will be initiated):');if(!externalReference?.trim())return;
    if(!this.confirm(`Record ${order.unitPricePaise*order.quantity/100} INR as manually settled for ${order.title}?`))return;
    this.api.recordSettlement({orderId:order.id,externalReference:externalReference.trim(),note:'Admin recorded manual settlement'}).subscribe({next:item=>this.settlements.update(items=>[item,...items]),error:()=>this.actionError.set('Settlement could not be recorded; it may already exist.')});
  }

  private confirm(message: string): boolean { return window.confirm(message); }
}
