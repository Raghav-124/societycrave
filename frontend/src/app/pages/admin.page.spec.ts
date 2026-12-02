import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { signal } from '@angular/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiService, AdminMembership, AdminUser, FoodOrder, Listing } from '../services/api.service';
import { AdminAuthService, AdminIdentity } from '../services/admin-auth.service';
import { AdminConsoleService } from '../services/admin-console.service';
import { ThemeService } from '../services/theme.service';
import { AdminPage } from './admin.page';

const admin: AdminIdentity = { id: 'admin-1', username: 'admin', role: 'ADMIN', mustChangePassword: false, lastSuccessfulLoginAt: null };
const marketplaceAdmin: AdminIdentity = { id: 'market-admin-1', username: 'market-admin', role: 'MARKETPLACE_ADMIN', mustChangePassword: false, lastSuccessfulLoginAt: null };
const user: AdminUser = { id: 'user-1', email: 'person@example.com', displayName: 'Person', role: 'RESIDENT' };
const membership: AdminMembership = {
  id: 'membership-1', status: 'ACTIVE', societyId: 'society-1', userId: 'user-1',
  userEmail: 'person@example.com', userDisplayName: 'Person', societyName: 'Maple Court',
  locality: 'North', city: 'Pune', unitNumber: 'A-402',
};
const listing: Listing = {
  id: 'listing-1', chefId: 'chef-1', societyId: 'society-1', title: 'Fresh thali', description: 'Lunch cooked today',
  chefName: 'Home Chef', chefCuisineSpecialties: 'Indian', chefFoodCategories: 'Thali', pricePaise: 18500,
  availableQuantity: 4, pickupInstructions: 'Lobby', status: 'ACTIVE', createdAt: '2026-01-01T12:00:00Z',
};
const order: FoodOrder = {
  id: 'order-1', societyId: 'society-1', chefId: 'chef-1', listingId: 'listing-1', title: 'Fresh thali',
  chefName: 'Home Chef', pickupInstructions: 'Lobby', residentUnitNumber: 'A-402', quantity: 2,
  unitPricePaise: 18500, status: 'PLACED', paymentMethod: 'CASH_ON_PICKUP', paymentStatus: 'UNPAID',
  createdAt: '2026-01-01T12:00:00Z',
};

describe('AdminPage', () => {
  const api = {
    adminPage: vi.fn((path: string) => of({
      items: path.endsWith('/users') ? [user]
        : path.endsWith('/memberships') ? [membership]
          : path.endsWith('/listings') ? [listing]
            : path.endsWith('/orders') ? [order] : [],
      page: 0, pageSize: 50, totalElements: 1, totalPages: 1, hasNext: false, hasPrevious: false,
    })),
    adminUsers: vi.fn(() => of([user])),
    adminMemberships: vi.fn(() => of([membership])),
    adminListings: vi.fn(() => of([listing])),
    adminOrders: vi.fn(() => of([order])),
    adminSocieties: vi.fn(() => of([])),
    adminSocietyDuplicates: vi.fn(() => of([])),
    adminIdentityAudit: vi.fn(() => of([])),
    adminChefs: vi.fn(() => of([])),
    adminPayments: vi.fn(() => of([])),
    adminMarketplaceAudit: vi.fn(() => of([])),
    retryAdminRefund: vi.fn(() => of({})),
    adminComplaints: vi.fn(() => of([])),
    adminSettlements: vi.fn(() => of([])),
    adminRefunds: vi.fn(() => of([])),
    unreadNotifications: vi.fn(() => of({ count: 0 })),
    adminReviews: vi.fn(() => of({ items: [], page: 0, size: 50, totalElements: 0 })),
    pickupOperations: vi.fn(() => of({ items: [], page: 0, size: 50, totalElements: 0 })),
    inspectComplaintMessages: vi.fn(() => of({ items: [], page: 0, size: 30, totalElements: 0 })),
    moderateManualSociety: vi.fn(() => of({})),
    moderateReview: vi.fn(() => of(undefined)),
    updateAdminUserRole: vi.fn(() => of({ ...user, role: 'MARKETPLACE_ADMIN' as const })),
    updateAdminMembershipStatus: vi.fn(() => of({ ...membership, status: 'REJECTED' as const })),
    deactivateAdminListing: vi.fn(() => of({ ...listing, status: 'INACTIVE' as const })),
  };
  const auth = {
    currentAdmin: signal<AdminIdentity | null>(admin),
    initialized: signal(true),
    logout: vi.fn(() => of(undefined)),
  };

  beforeEach(() => {
    auth.currentAdmin.set(admin);
    api.adminUsers.mockReturnValue(of([user]));
    api.adminMemberships.mockReturnValue(of([membership]));
    api.adminListings.mockReturnValue(of([listing]));
    api.adminOrders.mockReturnValue(of([order]));
    api.adminUsers.mockClear();
    api.adminMemberships.mockClear();
    api.adminListings.mockClear();
    api.adminOrders.mockClear();
    api.updateAdminUserRole.mockClear();
    api.updateAdminMembershipStatus.mockClear();
    api.deactivateAdminListing.mockClear();
    api.adminPage.mockClear();
    api.adminPage.mockImplementation((path: string) => of({
      items: path.endsWith('/users') ? [user]
        : path.endsWith('/memberships') ? [membership]
          : path.endsWith('/listings') ? [listing]
            : path.endsWith('/orders') ? [order] : [],
      page: 0, pageSize: 50, totalElements: 1, totalPages: 1, hasNext: false, hasPrevious: false,
    }));
    TestBed.configureTestingModule({
      imports: [AdminPage],
      providers: [
        provideRouter([]),
        { provide: ApiService, useValue: api },
        { provide: AdminAuthService, useValue: auth },
        { provide: AdminConsoleService, useValue: { search: vi.fn(() => of({ results: [], identityAvailable: true, marketplaceAvailable: true })) } },
        { provide: ThemeService, useValue: { preference: signal('light'), setPreference: vi.fn() } },
      ],
    });
  });

  it('loads the identity and marketplace sections for an ADMIN', () => {
    const fixture = TestBed.createComponent(AdminPage);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('User management');
    expect(fixture.nativeElement.textContent).toContain('Membership management');
    expect(fixture.nativeElement.textContent).toContain('Listing management');
    expect(fixture.nativeElement.textContent).toContain('Fresh thali');
    expect(fixture.nativeElement.textContent).toContain('Memberships matching filters');
    expect(api.adminPage).toHaveBeenCalledWith('/api/admin/identity/users', 0, '', { role: '' });
    expect(api.adminPage).toHaveBeenCalledWith('/api/admin/identity/memberships', 0, '', {});
  });

  it('hides Identity controls and calls only Marketplace APIs for MARKETPLACE_ADMIN', () => {
    auth.currentAdmin.set(marketplaceAdmin);
    const fixture = TestBed.createComponent(AdminPage);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).not.toContain('User management');
    expect(fixture.nativeElement.textContent).not.toContain('Membership management');
    expect(fixture.nativeElement.textContent).toContain('Listing management');
    expect(api.adminPage).not.toHaveBeenCalledWith('/api/admin/identity/users', expect.anything(), expect.anything(), expect.anything());
    expect(api.adminPage).toHaveBeenCalledWith('/api/admin/marketplace/listings', 0, '', {});
  });

  it('does not expose customer role promotion controls', () => {
    const fixture = TestBed.createComponent(AdminPage);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('#role-user-1')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('RESIDENT');
    expect(api.updateAdminUserRole).not.toHaveBeenCalled();
  });

  it('surfaces a marketplace error and clears its loading state', () => {
    api.adminPage.mockImplementation((path: string) => path.endsWith('/listings')
      ? throwError(() => ({ status: 503 }))
      : of({ items: [], page: 0, pageSize: 50, totalElements: 0, totalPages: 0, hasNext: false, hasPrevious: false }));
    const fixture = TestBed.createComponent(AdminPage);
    const component = fixture.componentInstance;
    fixture.detectChanges();

    expect(component.listingsLoading()).toBe(false);
    expect(fixture.nativeElement.textContent).toContain('This management list could not be loaded.');
  });

  it('loads the requested bounded server page for each management list', () => {
    api.adminPage.mockImplementation((path: string) => of({
      items: path.endsWith('/users') ? [user] : [],
      page: 0, pageSize: 50, totalElements: 101, totalPages: 3, hasNext: true, hasPrevious: false,
    }));
    const fixture = TestBed.createComponent(AdminPage);
    const component = fixture.componentInstance;
    fixture.detectChanges();

    component.goToPage(1);

    expect(component.adminPage()).toBe(1);
    expect(api.adminPage).toHaveBeenCalledWith('/api/admin/identity/users', 1, '', { role: '' });
    expect(api.adminPage).toHaveBeenCalledWith('/api/admin/marketplace/orders', 1, '', { paymentStatus: '' });
  });
});
