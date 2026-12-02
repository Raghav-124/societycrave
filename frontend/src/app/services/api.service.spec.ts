import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { ApiService } from './api.service';

describe('ApiService cash pickup', () => {
  let api: ApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(ApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('posts cash collection to the marketplace order route with the session cookie', () => {
    api.collectCash('order-123').subscribe();
    const request = http.expectOne('/api/marketplace/orders/order-123/collect-cash');
    expect(request.request.method).toBe('POST');
    expect(request.request.withCredentials).toBe(true);
    request.flush({});
  });

  it('uses the cancellation preview and echoes its exact quote version on confirmation', () => {
    const quote={orderId:'order-1',cancellable:true,orderTotalPaise:24_000,chargePaise:19_200,
      refundablePaise:4_800,chargePercent:80,reason:'Ready for pickup',freeCancellationDeadline:null,
      quotedOrderUpdatedAt:'2026-11-30T10:00:00Z',policyVersion:'v1',paymentMethod:'RAZORPAY' as const};
    api.cancellationPreview('order-1').subscribe(result=>expect(result).toEqual(quote));
    const preview=http.expectOne('/api/marketplace/orders/order-1/cancellation-preview');
    expect(preview.request.method).toBe('GET');
    preview.flush(quote);

    api.cancelOrder('order-1',quote).subscribe();
    const cancellation=http.expectOne('/api/marketplace/orders/order-1/cancel');
    expect(cancellation.request.method).toBe('POST');
    expect(cancellation.request.body).toEqual({quotedChargePaise:19_200,quotedOrderUpdatedAt:'2026-11-30T10:00:00Z'});
    cancellation.flush({});
  });

  it('sends profile photos as multipart data to Identity without setting a raw content-type header', () => {
    const file = new File(['image-bytes'], 'profile.webp', { type: 'image/webp' });
    api.uploadProfilePhoto(file).subscribe();
    const request = http.expectOne('/api/auth/profile-photo');
    expect(request.request.method).toBe('POST');
    expect(request.request.withCredentials).toBe(true);
    expect(request.request.body instanceof FormData).toBe(true);
    expect((request.request.body as FormData).get('photo')).toMatchObject({ name: 'profile.webp', type: 'image/webp', size: file.size });
    expect(request.request.headers.has('Content-Type')).toBe(false);
    request.flush({ id: 'member-1' });
  });

  it('routes photo removal, Google restoration and display preference to authenticated Identity APIs', () => {
    api.removeProfilePhoto().subscribe();
    http.expectOne('/api/auth/profile-photo').flush({ id: 'member-1' });
    api.restoreGoogleProfilePhoto().subscribe();
    http.expectOne('/api/auth/profile-photo/restore-google').flush({ id: 'member-1' });
    api.setAvatarPreference('INITIALS').subscribe();
    const preference = http.expectOne('/api/auth/profile-photo/preference');
    expect(preference.request.method).toBe('PUT');
    expect(preference.request.body).toEqual({ preference: 'INITIALS' });
    preference.flush({ id: 'member-1' });
  });
});
