import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { provideRouter, Router } from '@angular/router';
import { Observable, Subject, of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiService, Society, SocietyDiscoveryResponse } from '../services/api.service';
import { AuthService } from '../services/auth.service';
import { JoinPage } from './join.page';

const savedSociety: Society = {
  id: 's1', name: 'Maple Court', locality: 'North', city: 'Pune', pinCode: '411001',
  latitude: 18.52, longitude: 73.85, persisted: true,
};
const externalSociety: Society = {
  id: null, source: 'OPENSTREETMAP', externalPlaceId: 'WAY:42', name: 'Garden Apartments',
  locality: 'Central', city: 'Bhopal', pinCode: '462001', latitude: 23.2, longitude: 77.4,
};
const success: SocietyDiscoveryResponse = {
  societies: [savedSociety], providerStatus: 'SUCCESS', locality: '', city: '',
};

describe('JoinPage', () => {
  const api = {
    searchSocietyDiscovery: vi.fn(() => of(success)),
    nearbySocietyDiscovery: vi.fn(() => of(success)),
    registerSociety: vi.fn(() => of(savedSociety)),
    registerExternalSociety: vi.fn(() => of(savedSociety)),
    registerManualSociety: vi.fn(() => of({society:savedSociety,candidates:[],idempotentReplay:false})),
    joinSociety: vi.fn(() => of({ id: 'm1' })),
    activeMemberships: vi.fn(() => of([])),
  };
  const auth = {
    currentUser: signal(null),
    sessionVersion: signal(0),
    loading: signal(false),
    loadCurrentUser: vi.fn(() => of({})),
    logout: vi.fn(() => of(undefined)),
    expireSession: vi.fn(),
  };

  beforeEach(async () => {
    api.searchSocietyDiscovery.mockReturnValue(of(success));
    api.nearbySocietyDiscovery.mockReturnValue(of(success));
    api.registerSociety.mockReturnValue(of(savedSociety));
    api.registerExternalSociety.mockReturnValue(of(savedSociety));
    api.registerManualSociety.mockReturnValue(of({society:savedSociety,candidates:[],idempotentReplay:false}));
    api.joinSociety.mockReturnValue(of({ id: 'm1' }));
    api.activeMemberships.mockReturnValue(of([]));
    api.searchSocietyDiscovery.mockClear();
    api.nearbySocietyDiscovery.mockClear();
    api.registerSociety.mockClear();
    api.registerExternalSociety.mockClear();
    api.registerManualSociety.mockClear();
    auth.loadCurrentUser.mockReturnValue(of({}));
    await TestBed.configureTestingModule({
      imports: [JoinPage],
      providers: [
        provideRouter([]),
        { provide: ApiService, useValue: api },
        { provide: AuthService, useValue: auth },
      ],
    }).compileComponents();
  });

  it('searches only after submission and asks the user to confirm a society', () => {
    api.searchSocietyDiscovery.mockReturnValue(of({ ...success, societies: [savedSociety] }));
    const component = TestBed.createComponent(JoinPage).componentInstance;
    component.query = 'Maple Court';

    component.search();

    expect(api.searchSocietyDiscovery).toHaveBeenCalledWith('Maple Court');
    expect(component.results()).toEqual([savedSociety]);
    component.chooseSociety(component.results()[0]);
    expect(component.selected()).toBeNull();
    component.confirmSociety();
    expect(component.selected()?.id).toBe('s1');
  });

  it('routes map selection through the same external registration confirmation as a result card', () => {
    const registered = { ...savedSociety, id: 'saved-way-42', source: 'OPENSTREETMAP', externalPlaceId: 'WAY:42' };
    api.registerExternalSociety.mockReturnValue(of(registered));
    const component = TestBed.createComponent(JoinPage).componentInstance;
    component.results.set([externalSociety]);

    component.chooseSociety(externalSociety); // The marker click calls this same method.
    expect(component.selected()).toBeNull();
    component.confirmSociety();

    expect(api.registerExternalSociety).toHaveBeenCalledWith({ source: 'OPENSTREETMAP', externalPlaceId: 'WAY:42', residentialUseConfirmed:false });
    expect(component.selected()?.id).toBe('saved-way-42');
    expect(component.results()[0].id).toBe('saved-way-42');
  });

  it('keeps external registration errors visible before membership setup', () => {
    api.registerExternalSociety.mockReturnValue(new Observable(subscriber => subscriber.error({ status: 422 })));
    const component = TestBed.createComponent(JoinPage).componentInstance;
    component.chooseSociety(externalSociety);

    component.confirmSociety();

    expect(component.selected()).toBeNull();
    expect(component.membershipError()).toContain('could not verify');
    expect(component.registering()).toBe(false);
  });

  it('prevents overlapping registration requests and remains retryable after failure', () => {
    const request = new Subject<Society>();
    api.registerExternalSociety.mockReturnValue(request);
    const component = TestBed.createComponent(JoinPage).componentInstance;
    component.chooseSociety(externalSociety);

    component.confirmSociety();
    component.confirmSociety();

    expect(api.registerExternalSociety).toHaveBeenCalledTimes(1);
    expect(component.registering()).toBe(true);
    request.error({ status: 503 });
    expect(component.registering()).toBe(false);
    component.confirmSociety();
    expect(api.registerExternalSociety).toHaveBeenCalledTimes(2);
  });

  it('does not let a new search or selection replace an in-flight registration result', () => {
    const request = new Subject<Society>();
    api.registerExternalSociety.mockReturnValue(request);
    const component = TestBed.createComponent(JoinPage).componentInstance;
    component.chooseSociety(externalSociety);
    component.confirmSociety();
    component.query = 'other society';

    component.search();
    component.chooseSociety(savedSociety);

    expect(api.searchSocietyDiscovery).not.toHaveBeenCalled();
    expect(component.candidate()).toEqual(externalSociety);
    request.next({ ...externalSociety, id: 'registered-42' });
    expect(component.selected()?.id).toBe('registered-42');
  });

  it('treats null and undefined identifiers as external and keeps their stable identity separate', () => {
    const component = TestBed.createComponent(JoinPage).componentInstance;
    const missingId = { ...externalSociety, id: undefined };
    const nullId = { ...externalSociety, id: null };
    const otherPlace = { ...externalSociety, externalPlaceId: 'NODE:43' };

    expect(component.societyKey(missingId)).toBe(component.societyKey(nullId));
    expect(component.societyKey(nullId)).not.toBe(component.societyKey(otherPlace));
    expect(component.societyKey(savedSociety)).toBe('db:s1');
  });

  it('hides null, undefined, NaN and negative distances while accepting real zero distance', () => {
    const component = TestBed.createComponent(JoinPage).componentInstance;
    expect(component.hasValidDistance(null)).toBe(false);
    expect(component.hasValidDistance(undefined)).toBe(false);
    expect(component.hasValidDistance(Number.NaN)).toBe(false);
    expect(component.hasValidDistance(-0.1)).toBe(false);
    expect(component.hasValidDistance(0)).toBe(true);
    expect(component.hasValidDistance(1.4)).toBe(true);
  });

  it('distinguishes a genuinely empty provider response from a provider failure', () => {
    const component = TestBed.createComponent(JoinPage).componentInstance;
    const message = (component as unknown as { providerMessageFor(status: string, count: number): string }).providerMessageFor;
    expect(message.call(component, 'EMPTY', 0)).toContain('No residential places were found');
    expect(message.call(component, 'TIMEOUT', 0)).toContain('timed out');
  });

  it('reports location denial and leaves manual search available', () => {
    const original = Object.getOwnPropertyDescriptor(navigator, 'geolocation');
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: { getCurrentPosition: (_success: PositionCallback, failure: PositionErrorCallback) => failure({ code: 1 } as GeolocationPositionError) },
    });
    const component = TestBed.createComponent(JoinPage).componentInstance;

    component.findNearby();

    expect(component.error()).toContain('permission was denied');
    expect(component.loading()).toBe(false);
    if (original) Object.defineProperty(navigator, 'geolocation', original);
    else Reflect.deleteProperty(navigator, 'geolocation');
  });

  it('requires explicit residential-use confirmation for an ambiguous apartment result',()=>{
    const ambiguous={...externalSociety,residentialClassification:'AMBIGUOUS_APARTMENT' as const};
    const registered={...savedSociety,source:'OPENSTREETMAP',externalPlaceId:'WAY:42'};
    api.registerExternalSociety.mockReturnValue(of(registered));
    const component=TestBed.createComponent(JoinPage).componentInstance;
    component.chooseSociety(ambiguous);component.confirmSociety();
    expect(api.registerExternalSociety).not.toHaveBeenCalled();
    component.confirmResidentialUse=true;component.confirmSociety();
    expect(api.registerExternalSociety).toHaveBeenCalledWith({source:'OPENSTREETMAP',externalPlaceId:'WAY:42',residentialUseConfirmed:true});
  });

  it('keeps radius changes local until the resident explicitly searches the area',()=>{
    const component=TestBed.createComponent(JoinPage).componentInstance;
    component.setRadius(25);
    expect(component.radiusKm()).toBe(25);
    expect(api.nearbySocietyDiscovery).not.toHaveBeenCalled();
    component.setRadius(7);
    expect(component.radiusKm()).toBe(25);
  });

  it('submits a manual society with a stable place pin and resident declaration',()=>{
    const component=TestBed.createComponent(JoinPage).componentInstance;
    component.openManualSociety();
    component.manualPin.set({latitude:19.07,longitude:72.87,accuracyMeters:0});
    component.manualName='Harbor Homes';component.manualAddress='14 Market Road';component.manualLocality='Bandra';
    component.manualCity='Mumbai';component.manualState='Maharashtra';component.manualPinCode='400050';component.manualDeclaration=true;
    api.registerManualSociety.mockReturnValue(of({society:savedSociety,candidates:[],idempotentReplay:false}));
    component.submitManualSociety();
    expect(api.registerManualSociety).toHaveBeenCalledWith(expect.objectContaining({name:'Harbor Homes',city:'Mumbai',
      latitude:19.07,longitude:72.87,residentialDeclarationAccepted:true,confirmDistinctFromSuggestions:false}));
    expect(component.selected()).toEqual(savedSociety);
  });

  it('rejects inaccurate device coordinates before querying nearby societies', () => {
    const original = Object.getOwnPropertyDescriptor(navigator, 'geolocation');
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: { getCurrentPosition: (successCallback: PositionCallback) => successCallback({
        coords: { latitude: 23.2, longitude: 77.4, accuracy: 6_001 },
      } as GeolocationPosition) },
    });
    const component = TestBed.createComponent(JoinPage).componentInstance;

    component.findNearby();

    expect(component.error()).toContain('too approximate');
    expect(component.currentLocation()?.accuracyMeters).toBe(6_001);
    expect(api.nearbySocietyDiscovery).not.toHaveBeenCalled();
    if (original) Object.defineProperty(navigator, 'geolocation', original);
    else Reflect.deleteProperty(navigator, 'geolocation');
  });

  it('activates membership before presenting the optional photo step', () => {
    const fixture = TestBed.createComponent(JoinPage);
    const component = fixture.componentInstance;
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    component.chooseSociety(savedSociety);
    component.confirmSociety();
    component.unitNumber = 'A-402';
    component.selfDeclared = true;

    component.join();

    expect(api.joinSociety).toHaveBeenCalledWith({ societyId: 's1', unitNumber: 'A-402', selfDeclared: true });
    expect(auth.loadCurrentUser).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith('/profile?onboarding=photo');
  });

  it('uses a bounded browser-compatible flat or unit number pattern', () => {
    const fixture = TestBed.createComponent(JoinPage);
    fixture.componentInstance.chooseSociety(savedSociety);
    fixture.componentInstance.confirmSociety();
    fixture.detectChanges();
    const input = fixture.nativeElement.querySelector('#unit-number') as HTMLInputElement;

    input.value = 'A-402';
    expect(input.checkValidity()).toBe(true);
    input.value = '../private';
    expect(input.checkValidity()).toBe(false);
    input.value = `A${'1'.repeat(32)}`;
    expect(input.checkValidity()).toBe(false);
    fixture.destroy();
  });
});
