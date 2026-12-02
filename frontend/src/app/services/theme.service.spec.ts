import { ThemeService } from './theme.service';

describe('ThemeService', () => {
  afterEach(() => localStorage.removeItem('societycrave.theme-preference'));

  it('persists explicit preferences independently of auth state', () => {
    const theme = new ThemeService();

    theme.setPreference('dark');

    expect(theme.preference()).toBe('dark');
    expect(localStorage.getItem('societycrave.theme-preference')).toBe('dark');
    expect(document.documentElement.dataset['theme']).toBe('dark');
    theme.setPreference('light');
    expect(document.documentElement.dataset['theme']).toBe('light');
  });

  it('defaults an unknown saved value to system preference', () => {
    localStorage.setItem('societycrave.theme-preference', 'unexpected');
    const theme = new ThemeService();

    expect(theme.preference()).toBe('system');
    expect(['light', 'dark']).toContain(document.documentElement.dataset['theme']);
  });
});
