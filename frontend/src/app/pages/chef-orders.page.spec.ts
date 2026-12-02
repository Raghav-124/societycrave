import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { ApiService, FoodOrder } from '../services/api.service';
import { ChefOrdersPage } from './chef-orders.page';

describe('ChefOrdersPage fulfilment history', () => {
  const fulfilled: FoodOrder = {
    id: 'order-1', societyId: 'society-1', chefId: 'chef-1', listingId: 'listing-1',
    title: 'Paneer meal', chefName: 'Test Chef', pickupInstructions: 'Lobby', residentUnitNumber: 'A-1',
    quantity: 1, unitPricePaise: 12000, status: 'FULFILLED', paymentMethod: 'CASH_ON_PICKUP',
    paymentStatus: 'COLLECTED', createdAt: '2026-11-30T10:00:00Z',
  };

  it('keeps a completed pickup in order history after it leaves the active queue', () => {
    const api = { receivedOrders: vi.fn(() => of([fulfilled])) };
    TestBed.configureTestingModule({
      imports: [ChefOrdersPage],
      providers: [provideRouter([]), { provide: ApiService, useValue: api }],
    });
    const page = TestBed.createComponent(ChefOrdersPage).componentInstance;

    expect(page.activeOrders()).toEqual([]);
    expect(page.history()).toEqual([fulfilled]);
  });

  it('refreshes the list after a rejected OTP without logging the supplied code', () => {
    const api = {
      receivedOrders: vi.fn(() => of([{ ...fulfilled, status: 'READY_FOR_PICKUP' as const }])),
      verifyPickup: vi.fn(() => throwError(() => ({ status: 400 }))),
    };
    TestBed.configureTestingModule({
      imports: [ChefOrdersPage],
      providers: [provideRouter([]), { provide: ApiService, useValue: api }],
    });
    const page = TestBed.createComponent(ChefOrdersPage).componentInstance;
    const ready = { ...fulfilled, status: 'READY_FOR_PICKUP' as const };
    page.pickupInputs[ready.id] = '123456';

    page.verifyPickup(ready);

    expect(page.error()).toContain('did not match');
    expect(api.verifyPickup).toHaveBeenCalledWith(ready.id, '123456');
    expect(page.pickupInputs[ready.id]).toBe('');
    expect(api.receivedOrders).toHaveBeenCalledTimes(2);
    expect(page.activeOrders()).toEqual([ready]);
  });
});
