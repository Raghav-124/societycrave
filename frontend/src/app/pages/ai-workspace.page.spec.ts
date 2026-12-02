import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiService } from '../services/api.service';
import { AuthService, CurrentUser } from '../services/auth.service';
import { AiWorkspacePage } from './ai-workspace.page';

describe('AiWorkspacePage', () => {
  const user: CurrentUser = { id: 'resident-1', email: 'resident@example.com', displayName: 'Resident', role: 'RESIDENT', onboardingStatus: 'ACTIVE_MEMBERSHIP' };
  const auth = { currentUser: signal<CurrentUser | null>(user), sessionVersion: signal(1), loading: signal(false), logout: vi.fn(() => of(undefined)), expireSession: vi.fn() };
  const api = {
    activeMemberships: vi.fn(() => of([{ id: 'membership-1', societyId: 'society-1', societyName: 'Maple Court', locality: 'North', city: 'Pune', status: 'ACTIVE', unitNumber: 'A-1' }])),
    chef: vi.fn(() => throwError(() => ({ status: 404 }))),
    unreadNotifications: vi.fn(() => of({ count: 0 })),
    aiRecommendations: vi.fn(() => of({ recommendations: [], source: 'DETERMINISTIC', note: 'No matching meals.' })),
    aiNaturalSearch: vi.fn(() => of({ listings: [], filters: { terms: [], vegetarianOnly: false, maxPricePaise: null, favouriteChefsOnly: false }, source: 'DETERMINISTIC', note: 'Standard search.' })),
    aiListingDescription: vi.fn(() => of({ description: 'Editable draft', source: 'DETERMINISTIC', reviewNotice: 'Review before saving.' })),
    aiChefAdvice: vi.fn(() => of({ observedMetrics: [], suggestions: [], source: 'DETERMINISTIC', note: 'Local guidance.' })),
    aiChat: vi.fn(() => of({ answer: 'Open My orders.', source: 'DETERMINISTIC', recentOrderFacts: [] })),
  };

  beforeEach(async () => {
    auth.currentUser.set(user);
    auth.sessionVersion.set(1);
    api.activeMemberships.mockReturnValue(of([{ id: 'membership-1', societyId: 'society-1', societyName: 'Maple Court', locality: 'North', city: 'Pune', status: 'ACTIVE', unitNumber: 'A-1' }]));
    api.chef.mockReturnValue(throwError(() => ({ status: 404 })));
    api.aiNaturalSearch.mockReturnValue(of({ listings: [], filters: { terms: [], vegetarianOnly: false, maxPricePaise: null, favouriteChefsOnly: false }, source: 'DETERMINISTIC', note: 'Standard search.' }));
    await TestBed.configureTestingModule({
      imports: [AiWorkspacePage],
      providers: [provideRouter([]), { provide: AuthService, useValue: auth }, { provide: ApiService, useValue: api }],
    }).compileComponents();
  });

  it('loads only active memberships and requests recommendations for the selected society', () => {
    const fixture = TestBed.createComponent(AiWorkspacePage);
    const page = fixture.componentInstance;
    fixture.detectChanges();

    expect(page.societyId()).toBe('society-1');
    page.loadRecommendations();

    expect(api.aiRecommendations).toHaveBeenCalledWith({ societyId: 'society-1', dietaryPreferences: [], minPricePaise: null, maxPricePaise: null });
    expect(page.recommendations()?.source).toBe('DETERMINISTIC');
  });

  it('surfaces natural-search errors while leaving normal marketplace navigation available', () => {
    api.aiNaturalSearch.mockReturnValue(throwError(() => new Error('provider unavailable')));
    const fixture = TestBed.createComponent(AiWorkspacePage);
    const page = fixture.componentInstance;
    fixture.detectChanges();
    page.searchQuery = 'paneer dinner';
    page.searchMeals();

    expect(page.searchError()).toContain('Open Marketplace');
    expect(fixture.nativeElement.querySelector('a[href="/marketplace"]')).toBeTruthy();
  });
});
