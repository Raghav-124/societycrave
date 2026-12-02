import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ApiService, Complaint } from '../services/api.service';
import { AccountMenuComponent } from '../components/account-menu.component';
import { BrandComponent } from '../components/brand.component';

@Component({
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, AccountMenuComponent, BrandComponent],
  template: `
    <main class="page"><header><app-brand link="/dashboard" /><nav><a routerLink="/orders">My orders</a><app-account-menu /></nav></header>
      <p class="eyebrow">Resident & chef support</p><h1>Complaints</h1><p class="lead">Submit an issue and follow its status and response history.</p>
      <form class="panel" (ngSubmit)="submit()"><label>Category<select name="category" [(ngModel)]="category"><option>ORDER</option><option>PAYMENT</option><option>FOOD_QUALITY</option><option>CHEF_BEHAVIOR</option><option>APP_ISSUE</option><option>OTHER</option></select></label>
        <label>Order ID (optional)<input name="orderId" [(ngModel)]="orderId" placeholder="Attach this complaint to an order"></label>
        <label>What happened?<textarea name="description" [(ngModel)]="description" required maxlength="4000" minlength="10"></textarea></label>
        @if (error()) { <p class="error" role="alert">{{ error() }}</p> } @if (message()) { <p class="success" role="status">{{ message() }}</p> }
        <button [disabled]="saving() || description.trim().length < 10">{{ saving() ? 'Submitting…' : 'Submit complaint' }}</button></form>
      <section><h2>Your complaint history</h2>@if (loading()) { <p>Loading complaints…</p> } @else if (!complaints().length) { <p class="empty">No complaints have been submitted.</p> } @else { @for (item of complaints(); track item.id) { <article class="panel"><div class="row"><h3>{{ item.reference }} · {{ item.category.replaceAll('_',' ') }}</h3><span>{{ item.status.replaceAll('_',' ') }}</span></div><p>{{ item.description }}</p><small>{{ item.createdAt | date:'medium' }} · Order {{ item.orderId || 'not linked' }}</small><ol>@for (event of item.history; track event.createdAt) { <li>{{ event.toStatus.replaceAll('_',' ') }} · {{ event.note }} <small>{{ event.createdAt | date:'medium' }}</small></li> }</ol></article> } }</section>
    </main>
  `,
  styles: [`:host{display:block;min-height:100vh;background:var(--sc-page);color:var(--sc-ink)}.page{width:min(1480px,calc(100% - 48px));max-width:none;margin:auto;padding:26px}header,.row{display:flex;justify-content:space-between;align-items:center;gap:14px}header{margin-bottom:42px}.brand,a{color:var(--sc-brand);text-decoration:none;font-weight:700}nav{display:flex;gap:18px;align-items:center}.eyebrow{color:var(--sc-brand);text-transform:uppercase;letter-spacing:.1em;font-size:.75rem;font-weight:700}h1{font-size:clamp(2.3rem,6vw,3.5rem);margin:.25em 0}.lead{color:var(--sc-muted)}.panel{background:var(--sc-surface);border:1px solid var(--sc-line);border-radius:15px;padding:20px;margin:16px 0}.panel label{display:grid;gap:7px;margin:12px 0;font-weight:650}.panel input,.panel select,.panel textarea{padding:11px;border:1px solid var(--sc-line);border-radius:8px;font:inherit}.panel textarea{min-height:120px}.panel button{background:var(--sc-brand);color:white;border:0;padding:11px 16px;border-radius:8px;font-weight:700}.panel button:disabled{opacity:.6}.error{color:var(--sc-danger)}.success{color:var(--sc-community)}.empty{padding:18px;background:var(--sc-surface);border-radius:9px}ol{padding-left:22px}li{margin:8px 0}small{color:var(--sc-muted)}@media(max-width:600px){header{align-items:flex-start;flex-direction:column}.row{align-items:flex-start;flex-direction:column}}`],
})
/** Keeps complaint submission and resident history scoped to the signed-in user's service responses. */
export class ComplaintsPage {
  private readonly api=inject(ApiService); private readonly route=inject(ActivatedRoute);
  readonly complaints=signal<Complaint[]>([]); readonly loading=signal(true); readonly saving=signal(false); readonly error=signal(''); readonly message=signal('');
  category='ORDER'; description=''; orderId=this.route.snapshot.queryParamMap.get('orderId')||'';
  constructor(){this.load();}
  load():void{this.api.myComplaints().subscribe({next:items=>{this.complaints.set(items);this.loading.set(false);},error:()=>{this.loading.set(false);this.error.set('Complaint history could not be loaded.');}});}
  submit():void{this.saving.set(true);this.error.set('');this.message.set('');this.api.openComplaint({category:this.category,description:this.description.trim(),...(this.orderId.trim()?{orderId:this.orderId.trim()}:{})}).subscribe({next:item=>{this.saving.set(false);this.description='';this.message.set(`Complaint ${item.reference} submitted.`);this.load();},error:()=>{this.saving.set(false);this.error.set('Complaint could not be submitted. Check the order ID and try again.');}});}
}
