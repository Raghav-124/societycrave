import { CommonModule, CurrencyPipe, DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { AdminAuthService } from '../services/admin-auth.service';
import { AdminConsoleService, IdentityOverview, MarketplaceOverview } from '../services/admin-console.service';
import { AdminShellComponent } from '../components/admin-shell.component';

/** Presents actual service-owned aggregates and marks unavailable data rather than substituting zero. */
@Component({
  selector: 'app-admin-overview-page',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, CurrencyPipe, AdminShellComponent],
  template: `
    <app-admin-shell title="Overview">
      <div class="overview-page">
        <header class="page-heading"><div><p class="eyebrow">Platform operations</p><h1>Good work starts with a clear view.</h1><p>Current service metrics and operational tasks from SocietyCrave records.</p></div>
          <div class="date-filter"><label for="period">Date range</label><select id="period" [ngModel]="period()" (ngModelChange)="setPeriod($event)"><option value="1">Today</option><option value="7">Last 7 days</option><option value="30">Last 30 days</option><option value="90">Last 90 days</option><option value="all">All time</option><option value="custom">Custom range</option></select>
            @if(period()==='custom'){<div class="custom-dates"><label>From<input type="date" [(ngModel)]="fromDate" (change)="load()"></label><label>To<input type="date" [(ngModel)]="toDate" (change)="load()"></label></div>}
            <button type="button" class="refresh" (click)="load()" [disabled]="loading()">{{loading()?'Refreshing…':'Refresh'}}</button>
          </div>
        </header>
        @if (loading()) { <div class="loading" role="status">Loading live dashboard data…</div> }
        @if (identityError()) { <p class="service-warning" role="alert">Identity metrics are unavailable. Community numbers are not shown as zero.</p> }
        @if (marketplaceError()) { <p class="service-warning" role="alert">Marketplace metrics are unavailable. Marketplace numbers are not shown as zero.</p> }
        <section class="metric-grid" aria-label="Platform summary">
          @if (isSuperAdmin()) {
            <article class="metric"><span class="metric-icon rose">♙</span><small>Registered residents</small><strong>{{identity()?.registeredResidents ?? 'Unavailable'}}</strong><span>All registered accounts</span></article>
            <article class="metric"><span class="metric-icon blue">⌂</span><small>Active memberships</small><strong>{{identity()?.activeMemberships ?? 'Unavailable'}}</strong><span>Current membership status</span></article>
            <article class="metric"><span class="metric-icon amber">⌖</span><small>Society records</small><strong>{{identity()?.societies ?? 'Unavailable'}}</strong><span>{{identity()?.pendingSocietyModeration ?? '—'}} pending moderation</span></article>
          }
          <article class="metric"><span class="metric-icon rose">♨</span><small>Home chef profiles</small><strong>{{marketplace()?.chefs ?? 'Unavailable'}}</strong><span>Current profile count</span></article>
          <article class="metric"><span class="metric-icon green">▤</span><small>Available food listings</small><strong>{{marketplace()?.availableListings ?? 'Unavailable'}}</strong><span>{{marketplace()?.activeListings ?? '—'}} active of {{marketplace()?.totalListings ?? '—'}}</span></article>
          <article class="metric"><span class="metric-icon blue">▣</span><small>Orders in range</small><strong>{{marketplace()?.orders ?? 'Unavailable'}}</strong><span>{{marketplace()?.completedOrders ?? '—'}} fulfilled · {{marketplace()?.cancelledOrders ?? '—'}} cancelled</span></article>
          <article class="metric"><span class="metric-icon amber">✉</span><small>Open complaints</small><strong>{{marketplace()?.openComplaints ?? 'Unavailable'}}</strong><span>{{marketplace()?.inReviewComplaints ?? '—'}} in progress</span></article>
        </section>

        <section class="action-centre" id="actions" aria-labelledby="action-title">
          <div class="section-title"><div><p class="eyebrow">Needs attention</p><h2 id="action-title">Action centre</h2></div><span>Live queues</span></div>
          <div class="action-grid">
            @if(isSuperAdmin()){<a routerLink="/admin/societies" class="action-item"><span class="action-icon rose">⌂</span><span><strong>Society moderation</strong><small>Manual records awaiting review</small></span><b>{{identity()?.pendingSocietyModeration ?? '—'}}</b></a>}
            <a routerLink="/admin/complaints" [queryParams]="{status:'OPEN'}" class="action-item"><span class="action-icon amber">✉</span><span><strong>Open complaints</strong><small>Marketplace support queue</small></span><b>{{marketplace()?.openComplaints ?? '—'}}</b></a>
            <a routerLink="/admin/refunds" [queryParams]="{status:'PENDING'}" class="action-item"><span class="action-icon blue">↺</span><span><strong>Refunds in progress</strong><small>Requests awaiting reconciliation</small></span><b>{{marketplace()?.pendingRefunds ?? '—'}}</b></a>
            <a routerLink="/admin/settlements" class="action-item"><span class="action-icon green">₹</span><span><strong>Eligible pending settlements</strong><small>Collected, eligible order value</small></span><b>{{marketplace() ? (marketplace()!.eligiblePendingSettlementsPaise/100 | currency:'INR':'symbol':'1.0-0') : '—'}}</b></a>
          </div>
        </section>

        <section class="chart-grid">
          @if(isSuperAdmin()){
            <article class="chart-card"><div class="section-title"><div><p class="eyebrow">Community</p><h2>Resident registrations</h2></div><span>{{trendDescription()}}</span></div>
              @if(identity()?.residentRegistrations?.length){<svg class="line-chart" viewBox="0 0 600 190" role="img" aria-label="Daily resident registrations"><line x1="35" y1="158" x2="580" y2="158"/><line x1="35" y1="105" x2="580" y2="105"/><line x1="35" y1="52" x2="580" y2="52"/><polyline [attr.points]="residentLine()"/>
                @for(point of identity()!.residentRegistrations;track point.date;let i=$index){<circle [attr.cx]="chartX(i,identity()!.residentRegistrations.length)" [attr.cy]="chartY(point.count,identity()!.residentRegistrations)" r="4"><title>{{point.date}}: {{point.count}} registrations</title></circle>}
              </svg><p class="chart-caption">Registration records per UTC day. Hover points for exact values.</p><ul class="sr-list">@for(point of identity()!.residentRegistrations;track point.date){<li>{{point.date}}: {{point.count}} registrations</li>}</ul>}
              @else {<div class="empty-chart">No registrations in this range.</div>}
            </article>
          }
          <article class="chart-card"><div class="section-title"><div><p class="eyebrow">Order activity</p><h2>Orders by day</h2></div><span>{{trendDescription()}}</span></div>
            @if(marketplace()?.orderTrend?.length){<svg class="line-chart" viewBox="0 0 600 190" role="img" aria-label="Daily marketplace orders"><line x1="35" y1="158" x2="580" y2="158"/><line x1="35" y1="105" x2="580" y2="105"/><line x1="35" y1="52" x2="580" y2="52"/><polyline [attr.points]="ordersLine()"/>
              @for(point of marketplace()!.orderTrend;track point.date;let i=$index){<circle [attr.cx]="chartX(i,marketplace()!.orderTrend.length)" [attr.cy]="chartY(point.count,marketplace()!.orderTrend)" r="4"><title>{{point.date}}: {{point.count}} orders</title></circle>}
            </svg><p class="chart-caption">Orders created per UTC day. Hover points for exact values.</p><ul class="sr-list">@for(point of marketplace()!.orderTrend;track point.date){<li>{{point.date}}: {{point.count}} orders</li>}</ul>}
            @else if(marketplace()){<div class="empty-chart">No order activity in this range.</div>}@else{<div class="empty-chart">Marketplace data unavailable.</div>}
          </article>

          <article class="chart-card"><div class="section-title"><div><p class="eyebrow">Fulfilment</p><h2>Order status</h2></div><span>Orders created in range</span></div>
            @if(marketplace()?.orderStatuses?.length){<div class="bar-list">@for(item of marketplace()!.orderStatuses;track item.label){<div class="bar-row"><span>{{statusName(item.label)}}</span><div class="bar-track"><span [style.width.%]="barWidth(item.count,marketplace()!.orderStatuses)"></span></div><b>{{item.count}}</b></div>}</div><ul class="sr-list">@for(item of marketplace()!.orderStatuses;track item.label){<li>{{statusName(item.label)}}: {{item.count}}</li>}</ul>}
            @else if(marketplace()){<div class="empty-chart">No orders in this range.</div>}@else{<div class="empty-chart">Marketplace data unavailable.</div>}
          </article>

          <article class="chart-card finance-card"><div class="section-title"><div><p class="eyebrow">Finance</p><h2>Money movement</h2></div><span>Amounts in INR</span></div>
            @if(marketplace()){<div class="finance-grid"><div><small>Gross order value</small><strong>{{marketplace()!.grossOrderValuePaise/100|currency:'INR':'symbol':'1.0-2'}}</strong></div><div><small>Online captured</small><strong>{{marketplace()!.collectedOnlinePaise/100|currency:'INR':'symbol':'1.0-2'}}</strong></div><div><small>Cash collected</small><strong>{{marketplace()!.collectedCashPaise/100|currency:'INR':'symbol':'1.0-2'}}</strong></div><div><small>Refunds processed</small><strong>{{marketplace()!.processedRefundPaise/100|currency:'INR':'symbol':'1.0-2'}}</strong></div><div><small>Refund amount pending</small><strong>{{marketplace()!.pendingRefundPaise/100|currency:'INR':'symbol':'1.0-2'}}</strong></div><div><small>Pending chef settlements</small><strong>{{marketplace()!.eligiblePendingSettlementsPaise/100|currency:'INR':'symbol':'1.0-2'}}</strong></div></div><p class="finance-note">Order value is not platform revenue. Collected payments are shown before refunds; processed refunds are separate. Settlement eligibility follows the existing Marketplace rules.</p>}
            @else{<div class="empty-chart">Marketplace finance data unavailable.</div>}
          </article>

          <article class="chart-card"><div class="section-title"><div><p class="eyebrow">Community marketplace</p><h2>Food categories</h2></div><span>Ordered portions</span></div>
            @if(marketplace()?.categoryOrders?.length){<div class="bar-list">@for(item of marketplace()!.categoryOrders;track item.label){<div class="bar-row"><span>{{statusName(item.label)}}</span><div class="bar-track"><span class="category-bar" [style.width.%]="barWidth(item.count,marketplace()!.categoryOrders)"></span></div><b>{{item.count}}</b></div>}</div><p class="chart-caption">Uses the listing's current category because category is not snapshotted on historical orders.</p>}
            @else if(marketplace()){<div class="empty-chart">No category activity in this range.</div>}@else{<div class="empty-chart">Marketplace data unavailable.</div>}
          </article>
          <article class="chart-card"><div class="section-title"><div><p class="eyebrow">Home chefs</p><h2>Completed orders</h2></div><span>Top 10 in range</span></div>
            @if(marketplace()?.topChefs?.length){<div class="bar-list">@for(item of marketplace()!.topChefs;track item.chefName){<div class="bar-row"><span>{{item.chefName}}</span><div class="bar-track"><span class="chef-bar" [style.width.%]="chefWidth(item.completedOrders)"></span></div><b>{{item.completedOrders}}</b></div>}</div>}
            @else if(marketplace()){<div class="empty-chart">No completed orders in this range.</div>}@else{<div class="empty-chart">Marketplace data unavailable.</div>}
          </article>
        </section>
        <p class="data-note">Period metrics use UTC and server records. Chef profile and listing totals are current snapshots. Provider settlement or bank transfer is not implied by collected or eligible amounts.</p>
      </div>
    </app-admin-shell>
  `,
})
export class AdminOverviewPage {
  private readonly api = inject(AdminConsoleService);
  private readonly auth = inject(AdminAuthService);
  readonly period = signal('30');
  readonly identity = signal<IdentityOverview | null>(null);
  readonly marketplace = signal<MarketplaceOverview | null>(null);
  readonly identityError = signal(false);
  readonly marketplaceError = signal(false);
  readonly loading = signal(false);
  readonly isSuperAdmin = computed(() => this.auth.currentAdmin()?.role === 'ADMIN');
  fromDate = '';
  toDate = '';

  constructor() { this.load(); }

  setPeriod(value: string): void { this.period.set(value); if (value !== 'custom') this.load(); }

  /** Refreshes both owning services independently so one outage never appears as zero metrics. */
  load(): void {
    if (this.period() === 'custom' && (!this.fromDate || !this.toDate)) return;
    const range = this.range();
    this.loading.set(true); this.identityError.set(false); this.marketplaceError.set(false);
    const identity$ = this.isSuperAdmin() ? this.api.identityOverview(range).pipe(catchError(() => { this.identityError.set(true); return of(null); })) : of(null);
    const marketplace$ = this.api.marketplaceOverview(range).pipe(catchError(() => { this.marketplaceError.set(true); return of(null); }));
    forkJoin({ identity: identity$, marketplace: marketplace$ }).subscribe({
      next: values => { this.identity.set(values.identity); this.marketplace.set(values.marketplace); },
      error: () => { this.marketplaceError.set(true); },
      complete: () => this.loading.set(false),
    });
  }

  private range(): { from?: string; to?: string; allTime?: boolean } {
    if (this.period() === 'all') return { allTime: true };
    if (this.period() === 'custom') return { from: this.fromDate, to: this.toDate };
    const days = Number(this.period());
    const today = new Date();
    const to = today.toISOString().slice(0, 10);
    const fromDate = new Date(`${to}T00:00:00Z`); fromDate.setUTCDate(fromDate.getUTCDate() - Math.max(0, days - 1));
    const from = fromDate.toISOString().slice(0, 10);
    return { from, to };
  }

  trendDescription(): string { return this.period() === 'all' ? 'Recent 365 days · UTC' : 'Selected period · UTC'; }
  statusName(value: string): string { return value.replaceAll('_', ' ').toLowerCase().replace(/\b\w/g, letter => letter.toUpperCase()); }
  barWidth(value: number, values: { count: number }[]): number { return Math.max(1, values.length ? value / Math.max(...values.map(item => item.count), 1) * 100 : 0); }
  chefWidth(value: number): number { const list = this.marketplace()?.topChefs ?? []; return Math.max(1, value / Math.max(...list.map(item => item.completedOrders), 1) * 100); }
  chartX(index: number, length: number): number { return length < 2 ? 307 : 35 + index * 545 / (length - 1); }
  chartY(value: number, points: { count: number }[]): number { const max = Math.max(...points.map(point => point.count), 1); return 158 - (value / max) * 125; }
  residentLine(): string { const points=this.identity()?.residentRegistrations??[]; return points.map((point,index)=>`${this.chartX(index,points.length)},${this.chartY(point.count,points)}`).join(' '); }
  ordersLine(): string { const points=this.marketplace()?.orderTrend??[]; return points.map((point,index)=>`${this.chartX(index,points.length)},${this.chartY(point.count,points)}`).join(' '); }
}
