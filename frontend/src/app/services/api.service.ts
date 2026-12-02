import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { map, Observable } from 'rxjs';
import { AvatarPreference, CurrentUser, UserRole } from './auth.service';

export interface Society {
  id?: string | null;
  externalPlaceId?: string | null;
  source?: string;
  registered?: boolean;
  persisted?: boolean;
  name: string;
  locality: string;
  city: string;
  pinCode: string;
  latitude?: number | null;
  longitude?: number | null;
  address?: string;
  distanceKm?: number | null;
  verificationStatus?: string | null;
  residentialClassification?: 'CLEAR_RESIDENTIAL' | 'AMBIGUOUS_APARTMENT' | 'NON_RESIDENTIAL' | null;
  state?: string | null;
}

export type DiscoveryProviderStatus =
  | 'SUCCESS' | 'EMPTY' | 'DISABLED' | 'THROTTLED' | 'TIMEOUT'
  | 'HTTP_REJECTED' | 'INVALID_RESPONSE' | 'CONNECTIVITY_FAILURE' | 'PARTIAL';

export interface SocietyDiscoveryResponse {
  societies: Society[];
  providerStatus: DiscoveryProviderStatus;
  locality: string;
  city: string;
}

/** Metadata carried in response headers keeps existing admin array contracts intact. */
export interface AdminPageData<T> {
  items: T[];
  page: number;
  pageSize: number;
  totalElements: number;
  totalPages: number;
  hasNext: boolean;
  hasPrevious: boolean;
}

export interface Membership {
  id: string;
  status: 'ACTIVE' | 'PENDING' | 'REJECTED';
  societyId: string;
  societyName: string;
  locality: string;
  city: string;
  unitNumber: string;
}

export type MembershipStatus = 'ACTIVE' | 'PENDING' | 'REJECTED';

export interface AdminUser {
  id: string;
  email: string;
  displayName: string | null;
  role: UserRole;
}

export interface AdminMembership {
  id: string;
  status: MembershipStatus;
  societyId: string;
  userId: string;
  userEmail: string;
  userDisplayName: string | null;
  societyName: string;
  locality: string;
  city: string;
  unitNumber: string;
}

export interface Chef {
  id: string;
  societyId: string;
  displayName: string;
  profilePhotoUrl: string | null;
  bio: string;
  cuisineSpecialties: string;
  foodCategories: string;
  pickupInstructions: string;
}

export type FoodCategory = 'BREAKFAST' | 'MEALS' | 'THALI' | 'SNACKS' | 'DESSERTS' | 'BAKERY' | 'BEVERAGES' | 'OTHER';
export type FoodType = 'VEGETARIAN' | 'NON_VEGETARIAN' | 'UNSPECIFIED';

export interface Listing {
  id: string;
  chefId: string;
  societyId: string;
  title: string;
  description: string;
  chefName: string;
  chefCuisineSpecialties: string;
  chefFoodCategories: string;
  pricePaise: number;
  availableQuantity: number;
  pickupInstructions: string | null;
  foodCategory?: FoodCategory;
  foodType?: FoodType;
  cuisine?: string | null;
  ingredients?: string | null;
  allergenInformation?: string | null;
  pickupAvailableFrom?: string | null;
  pickupAvailableUntil?: string | null;
  photoUrl?: string | null;
  status: 'ACTIVE' | 'INACTIVE';
  createdAt: string;
}

export interface ListingInput {
  title: string;
  description: string;
  pricePaise: number;
  availableQuantity: number;
  pickupInstructions: string;
  foodCategory?: FoodCategory;
  foodType?: FoodType;
  cuisine?: string | null;
  ingredients?: string | null;
  allergenInformation?: string | null;
  pickupAvailableFrom?: string | null;
  pickupAvailableUntil?: string | null;
}

export type OrderStatus = 'PLACED' | 'ACCEPTED' | 'PREPARING' | 'READY_FOR_PICKUP' | 'FULFILLED' | 'CANCELLED';

/** Marketplace-owned order snapshot; monetary values remain integer paise over the HTTP boundary. */
export interface FoodOrder {
  residentUserId?: string;
  id: string;
  societyId: string;
  chefId: string;
  listingId: string;
  title: string;
  chefName: string;
  pickupInstructions: string | null;
  residentUnitNumber: string | null;
  quantity: number;
  unitPricePaise: number;
  status: OrderStatus;
  paymentMethod?: 'RAZORPAY' | 'CASH_ON_PICKUP';
  paymentStatus?: 'UNPAID' | 'PENDING' | 'PAID' | 'COLLECTED' | 'FAILED';
  paymentOrderId?: string | null;
  createdAt: string;
  customizationSnapshot?: string;
  specialInstructions?: string | null;
  cancellationReason?: string | null;
  cancelledAt?: string | null;
  acceptedAt?: string | null;
  preparingAt?: string | null;
  readyForPickupAt?: string | null;
  fulfilledAt?: string | null;
  updatedAt?: string;
  cancellationPolicyVersion?: string | null;
  cancellationChargePaise?: number | null;
  cancellationRefundPaise?: number | null;
  cancellationWaivedAt?: string | null;
}

export interface CancellationPreview {
  orderId: string;
  cancellable: boolean;
  orderTotalPaise: number;
  chargePaise: number;
  refundablePaise: number;
  chargePercent: number;
  reason: string;
  freeCancellationDeadline: string | null;
  quotedOrderUpdatedAt: string;
  policyVersion: string | null;
  paymentMethod: 'RAZORPAY' | 'CASH_ON_PICKUP';
}

export interface MarketplaceNotification { id:string; type:string; title:string; message:string; resourceType:string; resourceId:string; createdAt:string; readAt:string|null; }
export interface ChatMessage { id:string; orderId:string; senderUserId:string; body:string; createdAt:string; readAt:string|null; }
export interface Conversation { orderId:string; title:string; status:string; chefName:string; otherParticipantUserId:string; unreadCount:number; lastMessageAt:string|null; }
export interface Review { id:string; orderId:string; rating:number; body:string|null; createdAt:string; status:string; }
export interface AdminReview { id:string; orderId:string; rating:number; body:string|null; status:string; createdAt:string; listingTitle:string; chefName:string; }
export interface PickupOperation { orderId:string; orderStatus:string; attempts:number; generation:number; expiresAt:string; verifiedAt:string|null; updatedAt:string; }
export interface ChefRatingSummary { average:number; count:number; }
export interface Favourite { listingId:string|null; chefId:string|null; listingTitle:string|null; chefName:string|null; listingStatus:string|null; }
export interface CustomizationOption { id:string; label:string; priceAdjustmentPaise:number; }
export interface CustomizationGroup { id:string; name:string; required:boolean; minSelections:number; maxSelections:number; allowsMultiple:boolean; options:CustomizationOption[]; }
export interface InteractionPage<T> { items:T[]; page:number; size:number; totalElements:number; }
export interface AiListingCard { id:string; title:string; description:string; chefName:string; pricePaise:number; availableQuantity:number; foodCategories:string; }
export interface AiRecommendationResponse { recommendations:AiListingCard[]; source:'AI'|'DETERMINISTIC'; note:string; }
export interface AiSearchResponse { listings:AiListingCard[]; filters:{terms:string[];vegetarianOnly:boolean;maxPricePaise:number|null;favouriteChefsOnly:boolean}; source:'AI'|'DETERMINISTIC'; note:string; }
export interface AiDescriptionDraft { description:string; source:'AI'|'DETERMINISTIC'; reviewNotice:string; }
export interface AiMetric { label:string; value:number; unit:string; period:string; }
export interface AiChefAdvice { observedMetrics:AiMetric[]; suggestions:string[]; source:'AI'|'DETERMINISTIC'; note:string; }
export interface AiChatResponse { answer:string; source:'AI'|'DETERMINISTIC'; recentOrderFacts:string[]; }
export interface AiComplaintSummary { summary:string; category:string; suggestedPriority:string; suggestedNextAction:string; source:'AI'|'DETERMINISTIC'; reviewNotice:string; }

export interface AdminPayment {
  paymentId: string; orderId: string; residentUserId: string; provider: 'RAZORPAY' | 'CASH';
  providerOrderId: string | null; providerPaymentId: string | null; amountPaise: number;
  status: string; signatureVerified: boolean; createdAt: string; updatedAt: string;
}

export interface AdminAuditEvent {
  id: string; actorUserId: string; action: string; targetType: string; targetId: string;
  detail: string; createdAt: string;
}

/** Centralizes typed same-origin API calls and sends the HttpOnly session cookies with each request. */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);

  adminPage<T>(path: string, page: number, query = '', filters: Record<string, string> = {}): Observable<AdminPageData<T>> {
    let params = new HttpParams().set('page', page).set('size', 50);
    if (query.trim()) params = params.set('q', query.trim());
    Object.entries(filters).forEach(([key, value]) => { if (value) params = params.set(key, value); });
    return this.http.get<T[]>(path, { params, withCredentials: true, observe: 'response' }).pipe(map(response => ({
      items: response.body ?? [],
      page: this.headerNumber(response.headers.get('X-Page')),
      pageSize: this.headerNumber(response.headers.get('X-Page-Size')),
      totalElements: this.headerNumber(response.headers.get('X-Total-Elements')),
      totalPages: this.headerNumber(response.headers.get('X-Total-Pages')),
      hasNext: response.headers.get('X-Has-Next') === 'true',
      hasPrevious: response.headers.get('X-Has-Previous') === 'true',
    })));
  }

  private headerNumber(value: string | null): number {
    const parsed = value === null ? 0 : Number(value);
    return Number.isSafeInteger(parsed) && parsed >= 0 ? parsed : 0;
  }

  searchSocieties(query: { city?: string; locality?: string; pinCode?: string; name?: string }): Observable<Society[]> {
    let params = new HttpParams();
    Object.entries(query).forEach(([key, value]) => { if (value) params = params.set(key, value); });
    return this.http.get<Society[]>('/api/societies/search', { params, withCredentials: true });
  }

  searchSocietyDiscovery(query: string): Observable<SocietyDiscoveryResponse> {
    const params = new HttpParams().set('q', query.trim());
    return this.http.get<SocietyDiscoveryResponse>('/api/societies/discovery/search', { params, withCredentials: true });
  }

  joinSociety(payload: { societyId: string; unitNumber: string; selfDeclared: boolean }): Observable<Membership> {
    return this.http.post<Membership>('/api/memberships', payload, { withCredentials: true });
  }

  registerSociety(payload: { source: string; externalPlaceId: string }): Observable<Society> {
    return this.http.post<Society>('/api/societies/register', payload, { withCredentials: true });
  }

  registerExternalSociety(payload: { source:string; externalPlaceId:string; residentialUseConfirmed:boolean }): Observable<Society> {
    return this.http.post<Society>('/api/societies/register',payload,{withCredentials:true});
  }

  registerManualSociety(payload: { idempotencyKey:string; name:string; address:string; locality:string; city:string; state:string; pinCode:string; latitude:number; longitude:number; residentialDeclarationAccepted:boolean; confirmDistinctFromSuggestions:boolean }): Observable<{society:Society|null; candidates:Society[]; idempotentReplay:boolean}> {
    return this.http.post<{society:Society|null; candidates:Society[]; idempotentReplay:boolean}>('/api/societies/manual',payload,{withCredentials:true});
  }

  activeMemberships(): Observable<Membership[]> {
    return this.http.get<Membership[]>('/api/memberships/me', { withCredentials: true });
  }

  /** Uploads an image to Identity, which validates and stores an optimized private copy. */
  uploadProfilePhoto(file: File): Observable<CurrentUser> {
    const body = new FormData();
    body.append('photo', file, file.name);
    return this.http.post<CurrentUser>('/api/auth/profile-photo', body, { withCredentials: true });
  }

  removeProfilePhoto(): Observable<CurrentUser> {
    return this.http.delete<CurrentUser>('/api/auth/profile-photo', { withCredentials: true });
  }

  restoreGoogleProfilePhoto(): Observable<CurrentUser> {
    return this.http.post<CurrentUser>('/api/auth/profile-photo/restore-google', {}, { withCredentials: true });
  }

  setAvatarPreference(preference: AvatarPreference): Observable<CurrentUser> {
    return this.http.put<CurrentUser>('/api/auth/profile-photo/preference', { preference }, { withCredentials: true });
  }

  nearbySocieties(latitude: number, longitude: number, radiusKm = 10): Observable<Society[]> {
    const params = new HttpParams().set('lat', latitude).set('lon', longitude).set('radiusKm', radiusKm);
    return this.http.get<Society[]>('/api/societies/nearby', { params, withCredentials: true });
  }

  nearbySocietyDiscovery(latitude: number, longitude: number, radiusKm = 10): Observable<SocietyDiscoveryResponse> {
    const params = new HttpParams().set('lat', latitude).set('lon', longitude).set('radiusKm', radiusKm);
    return this.http.get<SocietyDiscoveryResponse>('/api/societies/discovery/nearby', { params, withCredentials: true });
  }

  chef(): Observable<Chef> {
    return this.http.get<Chef>('/api/marketplace/chefs/me', { withCredentials: true });
  }

  createChef(payload: Omit<Chef, 'id'>): Observable<Chef> {
    return this.http.post<Chef>('/api/marketplace/chefs', payload, { withCredentials: true });
  }

  /** Uploads a kitchen image to Marketplace for server-side validation and database storage. */
  uploadChefPhoto(file: File): Observable<{ photoUrl: string; contentType: string }> {
    const form = new FormData(); form.append('photo', file, file.name);
    return this.http.post<{ photoUrl: string; contentType: string }>('/api/marketplace/chefs/me/photo', form, { withCredentials: true });
  }

  removeChefPhoto(): Observable<void> {
    return this.http.delete<void>('/api/marketplace/chefs/me/photo', { withCredentials: true });
  }

  uploadListingPhoto(id: string, file: File): Observable<{ photoUrl: string; contentType: string }> {
    const form = new FormData(); form.append('photo', file, file.name);
    return this.http.post<{ photoUrl: string; contentType: string }>(`/api/marketplace/listings/${id}/photo`, form, { withCredentials: true });
  }

  removeListingPhoto(id: string): Observable<void> {
    return this.http.delete<void>(`/api/marketplace/listings/${id}/photo`, { withCredentials: true });
  }

  discover(societyId: string): Observable<Listing[]> {
    return this.http.get<Listing[]>('/api/marketplace/listings/discover', {
      params: new HttpParams().set('societyId', societyId), withCredentials: true,
    });
  }

  myListings(): Observable<Listing[]> {
    return this.http.get<Listing[]>('/api/marketplace/listings/mine', { withCredentials: true });
  }

  createListing(payload: ListingInput): Observable<Listing> {
    return this.http.post<Listing>('/api/marketplace/listings', payload, { withCredentials: true });
  }

  updateListing(id: string, payload: ListingInput): Observable<Listing> {
    return this.http.put<Listing>(`/api/marketplace/listings/${id}`, payload, { withCredentials: true });
  }

  deleteListing(id: string): Observable<void> {
    return this.http.delete<void>(`/api/marketplace/listings/${id}`, { withCredentials: true });
  }

  setListingActive(id: string, active: boolean): Observable<Listing> {
    return this.http.post<Listing>(`/api/marketplace/listings/${id}/${active ? 'activate' : 'deactivate'}`, {}, { withCredentials: true });
  }

  placeOrder(payload: { listingId: string; quantity: number; societyId: string; paymentMethod?: 'RAZORPAY' | 'CASH_ON_PICKUP'; selectedOptionIds?:string[]; specialInstructions?:string; cancellationPolicyAcknowledged: boolean }): Observable<FoodOrder> {
    return this.http.post<FoodOrder>('/api/marketplace/orders', payload, { withCredentials: true });
  }

  myOrders(): Observable<FoodOrder[]> {
    return this.http.get<FoodOrder[]>('/api/marketplace/orders/mine', { withCredentials: true });
  }

  order(id: string): Observable<FoodOrder> {
    return this.http.get<FoodOrder>(`/api/marketplace/orders/${id}`, { withCredentials: true });
  }

  receivedOrders(): Observable<FoodOrder[]> {
    return this.http.get<FoodOrder[]>('/api/marketplace/orders/received', { withCredentials: true });
  }

  updateOrderStatus(id: string, status: OrderStatus): Observable<FoodOrder> {
    return this.http.patch<FoodOrder>(`/api/marketplace/orders/${id}/status`, { status }, { withCredentials: true });
  }

  collectCash(id:string):Observable<FoodOrder>{return this.http.post<FoodOrder>(`/api/marketplace/orders/${id}/collect-cash`,{},{withCredentials:true});}

  conversations(): Observable<Conversation[]> { return this.http.get<Conversation[]>('/api/marketplace/conversations',{withCredentials:true}); }
  messages(orderId:string,page=0,size=30):Observable<InteractionPage<ChatMessage>> { return this.http.get<InteractionPage<ChatMessage>>(`/api/marketplace/orders/${orderId}/messages`,{params:new HttpParams().set('page',page).set('size',size),withCredentials:true}); }
  sendMessage(orderId:string,body:string):Observable<ChatMessage> { return this.http.post<ChatMessage>(`/api/marketplace/orders/${orderId}/messages`,{body},{withCredentials:true}); }
  notifications(page=0,size=30):Observable<InteractionPage<MarketplaceNotification>> { return this.http.get<InteractionPage<MarketplaceNotification>>('/api/marketplace/notifications',{params:new HttpParams().set('page',page).set('size',size),withCredentials:true}); }
  unreadNotifications():Observable<{count:number}> { return this.http.get<{count:number}>('/api/marketplace/notifications/unread-count',{withCredentials:true}); }
  aiRecommendations(payload:{societyId:string;dietaryPreferences:string[];minPricePaise:number|null;maxPricePaise:number|null}):Observable<AiRecommendationResponse>{return this.http.post<AiRecommendationResponse>('/api/marketplace/ai/recommendations',payload,{withCredentials:true});}
  aiNaturalSearch(payload:{societyId:string;query:string}):Observable<AiSearchResponse>{return this.http.post<AiSearchResponse>('/api/marketplace/ai/search',payload,{withCredentials:true});}
  aiListingDescription(payload:{dishName:string;ingredients:string;dietaryCategory:string;portionInformation:string;preparationDetails:string;specialCharacteristics:string}):Observable<AiDescriptionDraft>{return this.http.post<AiDescriptionDraft>('/api/marketplace/ai/listing-description',payload,{withCredentials:true});}
  aiChefAdvice(topic:string):Observable<AiChefAdvice>{return this.http.post<AiChefAdvice>('/api/marketplace/ai/chef-advice',{topic},{withCredentials:true});}
  aiChat(question:string):Observable<AiChatResponse>{return this.http.post<AiChatResponse>('/api/marketplace/ai/chat',{question},{withCredentials:true});}
  markNotificationRead(id:string):Observable<void> { return this.http.patch<void>(`/api/marketplace/notifications/${id}/read`,{},{withCredentials:true}); }
  markAllNotificationsRead():Observable<void> { return this.http.post<void>('/api/marketplace/notifications/read-all',{},{withCredentials:true}); }
  submitReview(orderId:string,rating:number,body?:string):Observable<Review> { return this.http.post<Review>(`/api/marketplace/orders/${orderId}/reviews`,{rating,body},{withCredentials:true}); }
  myReview(orderId:string):Observable<Review|null>{return this.http.get<Review|null>(`/api/marketplace/orders/${orderId}/reviews/mine`,{withCredentials:true});}
  editReview(id:string,rating:number,body?:string):Observable<Review> { return this.http.put<Review>(`/api/marketplace/reviews/${id}`,{rating,body},{withCredentials:true}); }
  listingReviews(id:string,page=0,size=20):Observable<InteractionPage<Review>> { return this.http.get<InteractionPage<Review>>(`/api/marketplace/listings/${id}/reviews`,{params:new HttpParams().set('page',page).set('size',size),withCredentials:true}); }
  chefRating(id:string):Observable<ChefRatingSummary>{return this.http.get<ChefRatingSummary>(`/api/marketplace/chefs/${id}/rating`,{withCredentials:true});}
  favourites():Observable<Favourite[]> { return this.http.get<Favourite[]>('/api/marketplace/favourites',{withCredentials:true}); }
  favouriteListing(id:string,active:boolean):Observable<void> { return active?this.http.put<void>(`/api/marketplace/favourites/listings/${id}`,{},{withCredentials:true}):this.http.delete<void>(`/api/marketplace/favourites/listings/${id}`,{withCredentials:true}); }
  favouriteChef(id:string,active:boolean):Observable<void> { return active?this.http.put<void>(`/api/marketplace/favourites/chefs/${id}`,{},{withCredentials:true}):this.http.delete<void>(`/api/marketplace/favourites/chefs/${id}`,{withCredentials:true}); }
  pickupCode(id:string):Observable<{code:string;expiresAt:string}> { return this.http.post<{code:string;expiresAt:string}>(`/api/marketplace/orders/${id}/pickup-code`,{},{withCredentials:true}); }
  verifyPickup(id:string,code:string):Observable<FoodOrder> { return this.http.post<FoodOrder>(`/api/marketplace/orders/${id}/verify-pickup`,{code},{withCredentials:true}); }
  listingCustomizations(id:string):Observable<CustomizationGroup[]> { return this.http.get<CustomizationGroup[]>(`/api/marketplace/listings/${id}/customizations`,{withCredentials:true}); }
  updateListingCustomizations(id:string,groups:unknown[]):Observable<CustomizationGroup[]> { return this.http.put<CustomizationGroup[]>(`/api/marketplace/listings/${id}/customizations`,{groups},{withCredentials:true}); }

  cancellationPreview(id: string): Observable<CancellationPreview> {
    return this.http.get<CancellationPreview>(`/api/marketplace/orders/${id}/cancellation-preview`, { withCredentials: true });
  }

  cancelOrder(id: string, preview: CancellationPreview): Observable<FoodOrder> {
    return this.http.post<FoodOrder>(`/api/marketplace/orders/${id}/cancel`, {
      quotedChargePaise: preview.chargePaise, quotedOrderUpdatedAt: preview.quotedOrderUpdatedAt,
    }, { withCredentials: true });
  }

  cancelOrderByChef(id: string, reason: string): Observable<FoodOrder> {
    return this.http.post<FoodOrder>(`/api/marketplace/orders/${id}/cancel-by-chef`, { reason }, { withCredentials: true });
  }
  refundHistory(orderId: string): Observable<RefundRecord[]> {
    return this.http.get<RefundRecord[]>(`/api/marketplace/payments/orders/${orderId}/refunds`, { withCredentials: true });
  }

  createRazorpayOrder(orderId: string): Observable<PaymentResponse> {
    return this.http.post<PaymentResponse>('/api/marketplace/payments/razorpay/orders', { orderId }, { withCredentials: true });
  }

  verifyRazorpayPayment(payload: { orderId: string; providerOrderId: string; providerPaymentId: string; signature: string }): Observable<PaymentResponse> {
    return this.http.post<PaymentResponse>('/api/marketplace/payments/razorpay/verify', payload, { withCredentials: true });
  }

  adminUsers(): Observable<AdminUser[]> {
    return this.http.get<AdminUser[]>('/api/admin/identity/users', { withCredentials: true });
  }
  adminSocieties(): Observable<Society[]> {
    return this.http.get<Society[]>('/api/admin/identity/societies', { withCredentials: true });
  }
  adminSocietyDuplicates(id:string):Observable<Society[]>{return this.http.get<Society[]>(`/api/admin/identity/societies/${id}/duplicate-candidates`,{withCredentials:true});}
  moderateManualSociety(id:string,approved:boolean):Observable<Society>{return this.http.patch<Society>(`/api/admin/identity/societies/${id}/moderation`,{approved},{withCredentials:true});}
  adminReviews(page=0,size=50,status=''):Observable<InteractionPage<AdminReview>>{let params=new HttpParams().set('page',page).set('size',size);if(status)params=params.set('status',status);return this.http.get<InteractionPage<AdminReview>>('/api/admin/marketplace/reviews',{params,withCredentials:true});}
  moderateReview(id:string,visible:boolean):Observable<void>{return this.http.patch<void>(`/api/admin/marketplace/reviews/${id}`,{visible},{withCredentials:true});}
  pickupOperations(page=0,size=50):Observable<InteractionPage<PickupOperation>>{const params=new HttpParams().set('page',page).set('size',size);return this.http.get<InteractionPage<PickupOperation>>('/api/admin/marketplace/pickup-verifications',{params,withCredentials:true});}
  inspectComplaintMessages(id:string,page=0,size=30):Observable<InteractionPage<ChatMessage>>{const params=new HttpParams().set('page',page).set('size',size);return this.http.get<InteractionPage<ChatMessage>>(`/api/admin/marketplace/complaints/${id}/messages`,{params,withCredentials:true});}
  adminIdentityAudit(): Observable<AdminAuditEvent[]> {
    return this.http.get<AdminAuditEvent[]>('/api/admin/identity/audit', { withCredentials: true });
  }

  adminMemberships(): Observable<AdminMembership[]> {
    return this.http.get<AdminMembership[]>('/api/admin/identity/memberships', { withCredentials: true });
  }

  updateAdminUserRole(userId: string, role: UserRole): Observable<AdminUser> {
    return this.http.patch<AdminUser>(`/api/admin/identity/users/${userId}/role`, { role }, { withCredentials: true });
  }

  updateAdminMembershipStatus(membershipId: string, status: MembershipStatus): Observable<AdminMembership> {
    return this.http.patch<AdminMembership>(`/api/admin/identity/memberships/${membershipId}/status`, { status }, { withCredentials: true });
  }

  adminListings(): Observable<Listing[]> {
    return this.http.get<Listing[]>('/api/admin/marketplace/listings', { withCredentials: true });
  }
  adminChefs(): Observable<Chef[]> {
    return this.http.get<Chef[]>('/api/admin/marketplace/chefs', { withCredentials: true });
  }
  adminPayments(): Observable<AdminPayment[]> {
    return this.http.get<AdminPayment[]>('/api/admin/marketplace/payments', { withCredentials: true });
  }
  adminMarketplaceAudit(): Observable<AdminAuditEvent[]> {
    return this.http.get<AdminAuditEvent[]>('/api/admin/marketplace/audit', { withCredentials: true });
  }

  adminOrders(): Observable<FoodOrder[]> {
    return this.http.get<FoodOrder[]>('/api/admin/marketplace/orders', { withCredentials: true });
  }

  deactivateAdminListing(listingId: string): Observable<Listing> {
    return this.http.post<Listing>(`/api/admin/marketplace/listings/${listingId}/deactivate`, {}, { withCredentials: true });
  }

  openComplaint(payload: { orderId?: string; category: string; description: string }): Observable<Complaint> {
    return this.http.post<Complaint>('/api/marketplace/complaints', payload, { withCredentials: true });
  }
  myComplaints(): Observable<Complaint[]> {
    return this.http.get<Complaint[]>('/api/marketplace/complaints', { withCredentials: true });
  }
  adminComplaints(): Observable<Complaint[]> {
    return this.http.get<Complaint[]>('/api/admin/marketplace/complaints', { withCredentials: true });
  }
  updateAdminComplaint(id: string, status: Complaint['status'], note: string): Observable<Complaint> {
    return this.http.patch<Complaint>(`/api/admin/marketplace/complaints/${id}`, { status, note }, { withCredentials: true });
  }
  aiComplaintSummary(id:string):Observable<AiComplaintSummary>{return this.http.post<AiComplaintSummary>(`/api/admin/marketplace/complaints/${id}/ai-summary`,{},{withCredentials:true});}
  chefEarnings(): Observable<ChefEarnings> {
    return this.http.get<ChefEarnings>('/api/marketplace/chefs/me/earnings', { withCredentials: true });
  }
  adminSettlements(): Observable<ChefSettlement[]> {
    return this.http.get<ChefSettlement[]>('/api/admin/marketplace/settlements', { withCredentials: true });
  }
  recordSettlement(payload: { orderId: string; externalReference: string; note: string }): Observable<ChefSettlement> {
    return this.http.post<ChefSettlement>('/api/admin/marketplace/settlements', payload, { withCredentials: true });
  }
  adminRefunds(): Observable<RefundRecord[]> {
    return this.http.get<RefundRecord[]>('/api/admin/marketplace/refunds', { withCredentials: true });
  }
  requestAdminRefund(payload: { orderId: string; amountPaise: number; reason: string; idempotencyKey: string }): Observable<RefundRecord> {
    return this.http.post<RefundRecord>('/api/admin/marketplace/refunds', payload, { withCredentials: true });
  }

  waiveCancellationCharge(orderId:string,reason:string):Observable<{orderId:string;waivedAmountPaise:number;revisedRefundPaise:number;paymentMethod:string}>{
    return this.http.post<{orderId:string;waivedAmountPaise:number;revisedRefundPaise:number;paymentMethod:string}>(
      `/api/admin/marketplace/orders/${orderId}/waive-cancellation-charge`,{reason},{withCredentials:true});
  }
  retryAdminRefund(refundId: string): Observable<RefundRecord> {
    return this.http.post<RefundRecord>(`/api/admin/marketplace/refunds/${refundId}/retry`, {}, { withCredentials: true });
  }
}

export interface PaymentResponse {
  id: string;
  orderId?: string;
  paymentId?: string;
  provider: 'RAZORPAY' | 'CASH';
  providerOrderId: string | null;
  providerPaymentId: string | null;
  amountPaise: number;
  status: string;
  signatureVerified: boolean;
  publicKeyId?: string | null;
}

export interface ComplaintHistoryEntry { actorUserId: string; fromStatus: string | null; toStatus: string; note: string; createdAt: string; }
/** Resident-visible complaint state and ordered administrative history. */
export interface Complaint {
  id: string; reference: string; createdByUserId: string; orderId: string | null; category: string;
  description: string; status: 'OPEN' | 'IN_PROGRESS' | 'RESOLVED' | 'CLOSED';
  createdAt: string; updatedAt: string; history: ComplaintHistoryEntry[];
}
/** Earnings are accounting totals; settlement history records evidence and never confirms a bank transfer. */
export interface ChefEarnings { eligiblePaise: number; recordedSettledPaise: number; pendingPaise: number; history: ChefSettlement[]; }
export interface ChefSettlement {
  id: string; orderId: string; chefUserId: string; amountPaise: number; externalReference: string;
  recordedByUserId: string; note: string; recordedAt: string;
}
export interface RefundRecord {
  id: string; orderId: string; requestedByUserId: string; amountPaise: number; reason: string;
  idempotencyKey?: string; providerRefundId: string | null;
  status: 'REQUESTED' | 'PENDING' | 'PROCESSED' | 'FAILED' | 'SUBMISSION_UNKNOWN'; createdAt: string; updatedAt: string;
}
