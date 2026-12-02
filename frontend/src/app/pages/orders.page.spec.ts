import { FoodOrder } from '../services/api.service';
import { OrdersPage } from './orders.page';
import { signal } from '@angular/core';

describe('OrdersPage payment labels', () => {
  const page = Object.create(OrdersPage.prototype) as OrdersPage;
  const order: FoodOrder = {
    id: 'order-1', societyId: 'society-1', chefId: 'chef-1', listingId: 'listing-1',
    title: 'Paneer meal', chefName: 'Test Chef', pickupInstructions: null, residentUnitNumber: null,
    quantity: 1, unitPricePaise: 12000, status: 'CANCELLED', paymentMethod: 'CASH_ON_PICKUP',
    paymentStatus: 'UNPAID', createdAt: '2026-11-30T10:00:00Z',
  };

  it('does not show cash due after an unpaid cash order is cancelled', () => {
    expect(page.paymentLabel(order)).toBe('Cash order cancelled · no cash collected');
  });

  it('preserves the collected-cash state on a fulfilled order', () => {
    expect(page.paymentLabel({ ...order, status: 'FULFILLED', paymentStatus: 'COLLECTED' }))
      .toBe('Cash on pickup · collected');
  });

  it('maps the actual backend lifecycle into the five tracker stages', () => {
    const page=Object.assign(Object.create(OrdersPage.prototype),{
      stages:[{status:'PLACED'},{status:'ACCEPTED'},{status:'PREPARING'},{status:'READY_FOR_PICKUP'},{status:'FULFILLED'}],
    }) as OrdersPage;
    expect(page.stageIndex('PLACED')).toBe(0);
    expect(page.stageIndex('PREPARING')).toBe(2);
    expect(page.stageIndex('READY_FOR_PICKUP')).toBe(3);
    expect(page.stageIndex('FULFILLED')).toBe(4);
    expect(page.stageIndex('CANCELLED')).toBe(-1);
  });

  it('uses actual transition timestamps and a server-defined pickup expiry', () => {
    const page=Object.assign(Object.create(OrdersPage.prototype),{
      stages:[],clockNow:signal(Date.parse('2026-11-30T10:00:00Z')),
    }) as OrdersPage;
    const orderWithTimes={...order,status:'READY_FOR_PICKUP' as const,acceptedAt:'2026-11-30T09:45:00Z',
      preparingAt:'2026-11-30T09:48:00Z',readyForPickupAt:'2026-11-30T09:58:00Z'};
    expect(page.stageTime(orderWithTimes,'PREPARING')).toBe('2026-11-30T09:48:00Z');
    expect(page.stageTime(orderWithTimes,'READY_FOR_PICKUP')).toBe('2026-11-30T09:58:00Z');
    expect(page.pickupRemaining('2026-11-30T10:01:05Z')).toBe('1:05');
    expect(page.pickupIsActive('2026-11-30T09:59:59Z')).toBe(false);
  });
});
