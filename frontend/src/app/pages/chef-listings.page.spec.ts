import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiService } from '../services/api.service';
import { AiDraftService } from '../services/ai-draft.service';
import { ChefListingsPage } from './chef-listings.page';

describe('ChefListingsPage', () => {
  const api = {
    myListings: vi.fn(() => of([])),
    createListing: vi.fn(() => of({})),
    updateListing: vi.fn(() => of({})),
    setListingActive: vi.fn(() => of({})),
  };

  beforeEach(async () => {
    api.myListings.mockReturnValue(of([]));
    api.createListing.mockReturnValue(of({}));
    api.updateListing.mockReturnValue(of({}));
    api.setListingActive.mockReturnValue(of({}));
    await TestBed.configureTestingModule({
      imports: [ChefListingsPage],
      providers: [provideRouter([]), { provide: ApiService, useValue: api }],
    }).compileComponents();
  });

  it('converts an INR listing price accurately to paise', () => {
    const component = TestBed.createComponent(ChefListingsPage).componentInstance;
    component.title = 'Fresh thali';
    component.description = 'Made today';
    component.priceRupees = 125.75;
    component.availableQuantity = 8;
    component.pickupInstructions = 'Lobby';

    component.save();

    expect(api.createListing).toHaveBeenCalledWith({
      title: 'Fresh thali', description: 'Made today', pricePaise: 12575,
      availableQuantity: 8, pickupInstructions: 'Lobby', foodCategory: 'OTHER', foodType: 'UNSPECIFIED',
      cuisine: null, ingredients: null, allergenInformation: null,
      pickupAvailableFrom: null, pickupAvailableUntil: null,
    });
  });

  it('rejects invalid price and quantity before calling the API', () => {
    const component = TestBed.createComponent(ChefListingsPage).componentInstance;
    component.title = 'Fresh thali';
    component.description = 'Made today';
    component.priceRupees = 0;
    component.availableQuantity = 2.5;

    component.save();

    expect(api.createListing).not.toHaveBeenCalled();
    expect(component.error()).toContain('positive price');
  });

  it('loads an AI draft into the editable listing form without saving it', () => {
    const drafts = TestBed.inject(AiDraftService);
    drafts.setDescription('A chef-reviewed draft using supplied ingredients.');
    const component = TestBed.createComponent(ChefListingsPage).componentInstance;

    expect(component.formVisible()).toBe(true);
    expect(component.description).toBe('A chef-reviewed draft using supplied ingredients.');
    expect(component.draftNotice()).toContain('submit this form to save');
    expect(api.createListing).not.toHaveBeenCalled();
  });
});
