import { Injectable, signal } from '@angular/core';

export type ThemePreference = 'system' | 'light' | 'dark';

const STORAGE_KEY = 'societycrave.theme-preference';

/** Persists only the display preference; it is intentionally independent of authentication state. */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  readonly preference = signal<ThemePreference>(this.readPreference());
  private readonly media = typeof window === 'undefined' ? null : window.matchMedia?.('(prefers-color-scheme: dark)') ?? null;

  constructor() {
    this.apply();
    this.media?.addEventListener?.('change', () => {
      if (this.preference() === 'system') this.apply();
    });
  }

  setPreference(value: ThemePreference): void {
    this.preference.set(value);
    try { localStorage.setItem(STORAGE_KEY, value); } catch { /* Storage can be disabled; the in-memory choice still works. */ }
    this.apply();
  }

  initialize(): void { this.apply(); }

  private readPreference(): ThemePreference {
    try {
      const value = localStorage.getItem(STORAGE_KEY);
      return value === 'light' || value === 'dark' ? value : 'system';
    } catch { return 'system'; }
  }

  private apply(): void {
    if (typeof document === 'undefined') return;
    const preference = this.preference();
    const dark = preference === 'dark' || (preference === 'system' && this.media?.matches === true);
    document.documentElement.dataset['theme'] = dark ? 'dark' : 'light';
    document.documentElement.style.colorScheme = dark ? 'dark' : 'light';
  }
}
