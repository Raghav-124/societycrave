import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, catchError, forkJoin, map, of } from 'rxjs';
import { AdminRole } from './admin-auth.service';

export interface AdminTrendPoint { date: string; count: number; }
export interface AdminCountPoint { label: string; count: number; }
export interface IdentityOverview {
  registeredResidents: number; activeMemberships: number; societies: number; pendingSocietyModeration: number;
  newResidents: number; newMemberships: number; residentRegistrations: AdminTrendPoint[]; membershipGrowth: AdminTrendPoint[]; timezone: string;
}
export interface MarketplaceOverview {
  chefs: number; totalListings: number; activeListings: number; availableListings: number; orders: number;
  completedOrders: number; cancelledOrders: number; grossOrderValuePaise: number; collectedOnlinePaise: number;
  collectedCashPaise: number; processedRefundPaise: number; pendingRefunds: number; pendingRefundPaise: number;
  openComplaints: number; inReviewComplaints: number; eligiblePendingSettlementsPaise: number;
  orderStatuses: AdminCountPoint[]; paymentProviders: AdminCountPoint[]; complaintStatuses: AdminCountPoint[];
  orderTrend: AdminTrendPoint[]; categoryOrders: AdminCountPoint[]; topChefs: { chefName: string; completedOrders: number }[]; timezone: string;
}
export interface AdminSearchResult { type: string; id: string; title: string; detail: string; route: string; }

/** Keeps administrative search and analytics inside their owning services and never requests full tables. */
@Injectable({ providedIn: 'root' })
export class AdminConsoleService {
  private readonly http = inject(HttpClient);

  identityOverview(range: { from?: string; to?: string; allTime?: boolean }): Observable<IdentityOverview> {
    return this.http.get<IdentityOverview>('/api/admin/identity/overview', { withCredentials: true, params: this.params(range) });
  }

  marketplaceOverview(range: { from?: string; to?: string; allTime?: boolean }): Observable<MarketplaceOverview> {
    return this.http.get<MarketplaceOverview>('/api/admin/marketplace/overview', { withCredentials: true, params: this.params(range) });
  }

  search(query: string, role: AdminRole): Observable<{ results: AdminSearchResult[]; identityAvailable: boolean; marketplaceAvailable: boolean }> {
    const marketplace = this.http.get<AdminSearchResult[]>('/api/admin/marketplace/search', {
      withCredentials: true, params: { q: query },
    }).pipe(catchError(() => of(null)));
    const identity = role === 'ADMIN'
      ? this.http.get<AdminSearchResult[]>('/api/admin/identity/search', { withCredentials: true, params: { q: query } }).pipe(catchError(() => of(null)))
      : of<AdminSearchResult[] | null>([]);
    return forkJoin({ marketplace, identity }).pipe(map(({ marketplace: marketplaceResults, identity: identityResults }) => ({
      results: [...(marketplaceResults ?? []), ...(identityResults ?? [])],
      identityAvailable: role !== 'ADMIN' || identityResults !== null,
      marketplaceAvailable: marketplaceResults !== null,
    })));
  }

  private params(range: { from?: string; to?: string; allTime?: boolean }): HttpParams {
    let params = new HttpParams();
    if (range.allTime) return params.set('allTime', 'true');
    if (range.from && range.to) params = params.set('from', range.from).set('to', range.to);
    return params;
  }
}
