import { Injectable, signal } from '@angular/core';
import type { Membership } from './api.service';

const KEY_PREFIX = 'societycrave.active-society.';

/** Stores a per-account UI selection; every Marketplace API still validates membership on the server. */
@Injectable({ providedIn: 'root' })
export class SocietyContextService {
  readonly activeSocietyId = signal('');
  readonly revision = signal(0);
  private ownerId = '';

  constructor() {
    if (typeof window !== 'undefined') window.addEventListener('storage', event => {
      if (this.ownerId && event.key === this.key(this.ownerId)) this.setFromStorage(event.newValue || '');
    });
  }

  /** Restores only a still-active membership belonging to this authenticated account. */
  initialize(userId: string, memberships: Membership[]): string {
    this.ownerId = userId;
    const allowed = new Set(memberships.filter(item => item.status === 'ACTIVE').map(item => item.societyId));
    let stored = '';
    try { stored = localStorage.getItem(this.key(userId)) || ''; } catch { /* Use the in-memory fallback. */ }
    const selected = allowed.has(stored) ? stored : memberships.filter(item => item.status === 'ACTIVE').length === 1
      ? memberships.find(item => item.status === 'ACTIVE')?.societyId || '' : '';
    this.publish(selected, false);
    return selected;
  }

  /** Changes local navigation context only after the supplied membership list confirms eligibility. */
  select(userId: string, societyId: string, memberships: Membership[]): boolean {
    if (!memberships.some(item => item.status === 'ACTIVE' && item.societyId === societyId)) return false;
    this.ownerId = userId;
    try { localStorage.setItem(this.key(userId), societyId); } catch { /* Selection remains usable for this page session. */ }
    this.publish(societyId, true);
    return true;
  }

  /** Drops in-memory society scope on logout while retaining each account's private preference. */
  clearSession(): void { this.ownerId = ''; this.publish('', true); }

  private setFromStorage(value: string): void { this.publish(value, true); }

  private publish(value: string, advanceRevision: boolean): void {
    if (this.activeSocietyId() === value) return;
    this.activeSocietyId.set(value);
    if (advanceRevision) this.revision.update(version => version + 1);
  }

  private key(userId: string): string { return `${KEY_PREFIX}${userId}`; }
}
