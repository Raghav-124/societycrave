import { CommonModule } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AdminAccount, AdminAccountAudit, AdminAuthService } from '../services/admin-auth.service';
import { AdminShellComponent } from '../components/admin-shell.component';

/** Super Admin account lifecycle screen; temporary secrets are submitted once and never returned by APIs. */
@Component({
  standalone: true,
  imports: [CommonModule, FormsModule, AdminShellComponent],
  template: `<app-admin-shell title="Administrator accounts"><div class="accounts-page">
    <section class="intro"><p class="eyebrow">Identity service</p><h1>Administrator accounts</h1><p>Super Admin credentials remain separate from Google customer accounts.</p></section>
    <section class="panel"><h2>Create Marketplace Admin</h2><form (ngSubmit)="create()" #form="ngForm"><label for="new-username">Username</label><input id="new-username" name="newUsername" [(ngModel)]="username" required minlength="3" maxlength="64" autocomplete="off" /><label for="temporary-password">Temporary password</label><input id="temporary-password" name="temporaryPassword" [(ngModel)]="temporaryPassword" type="password" required minlength="14" maxlength="128" autocomplete="new-password" /><small>At least 14 characters with upper and lower case letters, a number and a symbol. It is shown once to the account operator and must be changed at sign in.</small><button [disabled]="busy() || form.invalid">{{busy() ? 'Creating…' : 'Create account'}}</button></form></section>
    @if(error()){<p class="error" role="alert">{{error()}}</p>}@if(message()){<p class="success" role="status">{{message()}}</p>}
    <section class="panel"><h2>Account status</h2>@if(loading()){<p role="status">Loading accounts…</p>}@else if(!accounts().length){<p>No Marketplace Admin accounts are configured.</p>}@else{<div class="table-wrap"><table><thead><tr><th>Username</th><th>Status</th><th>Password</th><th>Last sign in</th><th>Actions</th></tr></thead><tbody>@for(account of accounts();track account.id){<tr><td>{{account.username}}</td><td>{{account.active?'Active':'Disabled'}}</td><td>{{account.mustChangePassword?'Change required':'Set'}}</td><td>{{account.lastSuccessfulLoginAt?(account.lastSuccessfulLoginAt|date:'medium'):'Never'}}</td><td><button type="button" (click)="reset(account)" [disabled]="busy()">Reset password</button><button type="button" (click)="toggle(account)" [disabled]="busy()">{{account.active?'Deactivate':'Activate'}}</button></td></tr>}</tbody></table></div>}</section>
    <section class="panel"><h2>Recent account activity</h2>@if(auditLoading()){<p role="status">Loading activity…</p>}@else if(!accountActivity().length){<p>No account lifecycle events have been recorded.</p>}@for(item of accountActivity();track item.id){<p>{{item.createdAt|date:'medium'}} · {{item.actorUsername||'System'}} · {{item.action}} · {{item.targetUsername||'—'}} · {{item.outcome}}</p>}</section>
  </div></app-admin-shell>`,
  styles: [`:host{display:block;min-height:100vh;background:var(--sc-page);color:var(--sc-ink)}.accounts-page{width:min(100% - 32px,1280px);margin:auto;padding:24px 0 56px}header{display:flex;justify-content:space-between;align-items:center;gap:16px}nav{display:flex;gap:14px;align-items:center}a{color:var(--sc-brand)}button{padding:10px 14px;border:0;border-radius:9px;background:var(--sc-brand);color:#fff;font:inherit;cursor:pointer}button:disabled{opacity:.6}.intro{padding:32px 0}.panel{margin:18px 0;padding:clamp(18px,3vw,28px);border:1px solid var(--sc-line);border-radius:16px;background:var(--sc-surface)}form{display:grid;gap:10px;max-width:640px}input{padding:11px;border:1px solid var(--sc-line);border-radius:8px;background:var(--sc-surface);color:var(--sc-ink);font:inherit}small{color:var(--sc-muted)}.table-wrap{overflow-x:auto}table{width:100%;border-collapse:collapse}th,td{text-align:left;padding:12px;border-bottom:1px solid var(--sc-line)}td:last-child{white-space:nowrap}td button{margin:3px}.error{color:#b42318}.success{color:#27864a}.eyebrow{color:var(--sc-muted);text-transform:uppercase;letter-spacing:.1em;font-size:.75rem}@media(max-width:600px){header{align-items:flex-start;flex-direction:column}.accounts-page{width:min(100% - 20px,1280px)}}`],
})
export class AdminAccountsPage implements OnInit {
  private readonly auth = inject(AdminAuthService);
  readonly accounts = signal<AdminAccount[]>([]);
  readonly loading = signal(true);
  readonly auditLoading = signal(true);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly message = signal('');
  readonly accountActivity = signal<AdminAccountAudit[]>([]);
  username = '';
  temporaryPassword = '';
  ngOnInit(): void { this.load(); }

  create(): void {
    if (this.busy()) return;
    this.busy.set(true); this.error.set(''); this.message.set('');
    this.auth.createMarketplaceAdmin(this.username, this.temporaryPassword).subscribe({
      next: () => { this.username = ''; this.temporaryPassword = ''; this.message.set('Marketplace Admin account created. Share the temporary password through your approved secure channel.'); this.load(); },
      error: () => { this.error.set('The account could not be created. Check the username and password requirements.'); this.busy.set(false); },
      complete: () => this.busy.set(false),
    });
  }

  reset(account: AdminAccount): void {
    const temporaryPassword = window.prompt(`Enter a temporary password for ${account.username}`);
    if (!temporaryPassword || this.busy()) return;
    if (!window.confirm(`Reset ${account.username}'s password and revoke existing sessions?`)) return;
    this.busy.set(true); this.error.set('');
    this.auth.resetMarketplacePassword(account.username, temporaryPassword).subscribe({
      next: () => { this.message.set('Password reset. The next sign in must change it.'); this.load(); },
      error: () => { this.error.set('Password reset failed. Check the temporary password requirements.'); this.busy.set(false); },
      complete: () => this.busy.set(false),
    });
  }

  toggle(account: AdminAccount): void {
    const active = !account.active;
    if (!window.confirm(`${active ? 'Activate' : 'Deactivate'} ${account.username}? Existing sessions will be revoked.`) || this.busy()) return;
    this.busy.set(true); this.error.set('');
    this.auth.setMarketplaceAdminActive(account.username, active).subscribe({
      next: () => { this.message.set(`Account ${active ? 'activated' : 'deactivated'}.`); this.load(); },
      error: () => { this.error.set('Account status could not be changed.'); this.busy.set(false); },
      complete: () => this.busy.set(false),
    });
  }

  private load(): void {
    this.loading.set(true);
    this.auth.accounts().subscribe({
      next: items => this.accounts.set(items),
      error: () => { this.error.set('Administrator accounts could not be loaded.'); this.loading.set(false); this.busy.set(false); },
      complete: () => { this.loading.set(false); this.busy.set(false); },
    });
    this.auditLoading.set(true);
    this.auth.accountAudit().subscribe({
      next: items => this.accountActivity.set(items),
      error: () => { this.error.set('Administrator activity could not be loaded.'); this.auditLoading.set(false); },
      complete: () => this.auditLoading.set(false),
    });
  }
}
