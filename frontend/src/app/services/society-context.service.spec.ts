import { afterEach, describe, expect, it } from 'vitest';
import { Membership } from './api.service';
import { SocietyContextService } from './society-context.service';

const memberships: Membership[] = [
  { id: 'm1', status: 'ACTIVE', societyId: 's1', societyName: 'Maple', locality: 'North', city: 'Pune', unitNumber: 'A-1' },
  { id: 'm2', status: 'ACTIVE', societyId: 's2', societyName: 'Lake', locality: 'West', city: 'Pune', unitNumber: 'B-2' },
  { id: 'm3', status: 'PENDING', societyId: 's3', societyName: 'Hill', locality: 'East', city: 'Pune', unitNumber: 'C-3' },
];

describe('SocietyContextService', () => {
  afterEach(() => localStorage.clear());

  it('remembers a confirmed active society per user and rejects pending membership selection', () => {
    const context = new SocietyContextService();
    expect(context.initialize('user-a', memberships)).toBe('');
    expect(context.select('user-a', 's2', memberships)).toBe(true);
    expect(context.select('user-a', 's3', memberships)).toBe(false);
    expect(new SocietyContextService().initialize('user-a', memberships)).toBe('s2');
    expect(new SocietyContextService().initialize('user-b', memberships)).toBe('');
  });

  it('selects a sole active society and clears in-memory context on logout', () => {
    const context = new SocietyContextService();
    expect(context.initialize('user-a', [memberships[0]])).toBe('s1');
    context.clearSession();
    expect(context.activeSocietyId()).toBe('');
  });
});
