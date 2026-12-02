import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiService, Listing, Membership } from '../services/api.service';
import { MarketplacePage } from './marketplace.page';
import { AuthService } from '../services/auth.service';
import { signal } from '@angular/core';

const memberships: Membership[] = [
  { id: 'm1', status: 'ACTIVE', societyId: 's1', societyName: 'Maple Court', locality: 'North', city: 'Pune', unitNumber: 'A-1' },
  { id: 'm2', status: 'ACTIVE', societyId: 's2', societyName: 'Lake View', locality: 'West', city: 'Pune', unitNumber: 'B-2' },
];
const listing: Listing = {
  id: 'l1', chefId: 'c1', societyId: 's1', title: 'Fresh thali', description: 'Lunch cooked today',
  chefName: 'Home Chef', chefCuisineSpecialties: 'North Indian', chefFoodCategories: 'Thali',
  pricePaise: 18500, availableQuantity: 4, pickupInstructions: 'Lobby', status: 'ACTIVE', createdAt: '2026-01-01T12:00:00Z',
  foodCategory: 'THALI', foodType: 'VEGETARIAN', cuisine: 'North Indian', ingredients: 'Paneer, rice',
};

describe('MarketplacePage', () => {
  const api = {
    activeMemberships: vi.fn(() => of(memberships)),
    discover: vi.fn(() => of([listing])),
    placeOrder: vi.fn(() => of({})),
    favourites: vi.fn(() => of([])),
    chefRating: vi.fn(() => of({ average: 0, count: 0 })),
    listingCustomizations: vi.fn(() => of([])),
    listingReviews: vi.fn(() => of({ items: [], page: 0, size: 20, totalElements: 0 })),
    favouriteListing: vi.fn(() => of(undefined)),
    favouriteChef: vi.fn(() => of(undefined)),
  };

  beforeEach(() => {
    localStorage.clear();
    api.activeMemberships.mockReturnValue(of(memberships));
    api.discover.mockReturnValue(of([listing]));
    api.placeOrder.mockReturnValue(of({}));
    api.favourites.mockReturnValue(of([]));
    api.chefRating.mockReturnValue(of({ average: 0, count: 0 }));
    api.listingCustomizations.mockReturnValue(of([]));
    api.listingReviews.mockReturnValue(of({ items: [], page: 0, size: 20, totalElements: 0 }));
    TestBed.configureTestingModule({
      imports: [MarketplacePage],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: { get: () => null } } } },
        { provide: ApiService, useValue: api },
        { provide: AuthService, useValue: { currentUser: signal({ id: 'resident-1' }) } },
      ],
    });
  });

  it('does not silently select a society when a member has multiple active memberships', () => {
    const component = TestBed.createComponent(MarketplacePage).componentInstance;

    expect(component.societyId()).toBe('');
    expect(api.discover).not.toHaveBeenCalled();

    component.selectSociety('s2');

    expect(api.discover).toHaveBeenCalledWith('s2');
    expect(component.societyId()).toBe('s2');
  });

  it('places a pickup order for the selected society and refreshes the menu', () => {
    const component = TestBed.createComponent(MarketplacePage).componentInstance;
    component.selectSociety('s1');
    component.cancellationPolicyAcknowledged = true;
    component.quantities[listing.id] = 2;
    component.configureListing(listing);

    component.order(listing);

    expect(api.placeOrder).toHaveBeenCalledWith({ listingId: 'l1', quantity: 2, societyId: 's1', selectedOptionIds: [], specialInstructions: '', cancellationPolicyAcknowledged: true });
    expect(component.message()).toContain('Pickup request placed');
    expect(component.listings()).toEqual([listing]);
  });

  it('surfaces insufficient stock rather than reporting order success', () => {
    api.placeOrder.mockReturnValue(throwError(() => ({ status: 409 })));
    const component = TestBed.createComponent(MarketplacePage).componentInstance;
    component.selectSociety('s1');
    component.cancellationPolicyAcknowledged = true;
    component.configureListing(listing);

    component.order(listing);

    expect(component.error()).toContain('no longer available');
    expect(component.message()).toBe('');
  });

  it('does not place an order before the resident acknowledges cancellation terms', () => {
    const component = TestBed.createComponent(MarketplacePage).componentInstance;
    component.selectSociety('s1');
    component.configureListing(listing);
    component.order(listing);
    expect(api.placeOrder).not.toHaveBeenCalled();
    expect(component.error()).toContain('acknowledge the cancellation policy');
  });

  it('filters actual society listings by category, dietary type and ingredient text', () => {
    const page = TestBed.createComponent(MarketplacePage).componentInstance;
    page.selectSociety('s1');
    page.query = 'paneer'; page.category = 'THALI'; page.dietaryFilter = 'VEGETARIAN';
    expect(page.filtered()).toEqual([listing]);
    page.dietaryFilter = 'NON_VEGETARIAN';
    expect(page.filtered()).toEqual([]);
  });

  it('clears stale society menu and favourites on society switching', () => {
    api.discover.mockReturnValueOnce(of([listing])).mockReturnValueOnce(of([]));
    const page = TestBed.createComponent(MarketplacePage).componentInstance;
    page.selectSociety('s1');
    page.favouriteListings.set(new Set(['l1']));
    page.selectSociety('s2');
    expect(page.societyId()).toBe('s2');
    expect(page.listings()).toEqual([]);
    expect(page.favouriteListings()).toEqual(new Set());
  });
});
