import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { PublicInfoPage } from './public-info.page';

describe('PublicInfoPage', () => {
  it('explains the marketplace purpose, mission, vision, and benefits without unsupported claims', async () => {
    await TestBed.configureTestingModule({ imports: [PublicInfoPage], providers: [provideRouter([]),
      { provide: ActivatedRoute, useValue: { snapshot: { data: { kind: 'about' } } } }] }).compileComponents();
    const fixture = TestBed.createComponent(PublicInfoPage); fixture.detectChanges();
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('The problem we address');
    expect(text).toContain('Our purpose');
    expect(text).toContain('Our mission');
    expect(text).toContain('Our vision');
    expect(text).toContain('For residents');
    expect(text).toContain('For home chefs');
    expect(text).toContain('active society');
    expect(text).toContain('not independent proof of residence');
  });

  it('presents both founders with original portraits after the mission and vision', async () => {
    await TestBed.configureTestingModule({ imports: [PublicInfoPage], providers: [provideRouter([]),
      { provide: ActivatedRoute, useValue: { snapshot: { data: { kind: 'about' } } } }] }).compileComponents();
    const fixture = TestBed.createComponent(PublicInfoPage); fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    const headings = Array.from(root.querySelectorAll('h2')).map(heading => heading.textContent?.trim());
    expect(headings.indexOf('Our vision')).toBeLessThan(headings.indexOf('Meet the Founders'));

    const profiles = Array.from(root.querySelectorAll<HTMLElement>('.founder-card'));
    expect(profiles.length).toBe(2);
    expect(profiles.map(profile => profile.querySelector('h3')?.textContent?.trim())).toEqual([
      'Raghav Agrawal', 'Pratham Gupta'
    ]);
    for (const profile of profiles) {
      expect(profile.textContent).toContain('Co-Founder & Developer');
      const portrait = profile.querySelector('img');
      expect(portrait?.getAttribute('alt')).toMatch(/^Portrait of /);
      expect(portrait?.getAttribute('width')).toBe('112');
      expect(portrait?.getAttribute('height')).toBe('112');
    }
    expect(profiles[0].querySelector('img')?.getAttribute('src')).toBe('/images/founders/raghav.jpg');
    expect(profiles[1].querySelector('img')?.getAttribute('src')).toBe('/images/founders/pratham.png');
    expect(root.querySelector('.founders-intro')?.textContent).toContain('The minds behind SocietyCrave');
    expect(root.textContent).toContain('bridge the gap between local home chefs and residents through technology');
  });

  it('describes the configured cancellation terms without a refund-time promise', async () => {
    await TestBed.configureTestingModule({ imports: [PublicInfoPage], providers: [provideRouter([]),
      { provide: ActivatedRoute, useValue: { snapshot: { data: { kind: 'cancellation' } } } }] }).compileComponents();
    const fixture = TestBed.createComponent(PublicInfoPage); fixture.detectChanges();
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('25%');
    expect(text).toContain('80%');
    expect(text).toContain('not automatically charged');
    expect(text).not.toContain('within 5-7 business days');
  });

  it('connects public support to the existing authenticated complaint flow', async () => {
    await TestBed.configureTestingModule({ imports: [PublicInfoPage], providers: [provideRouter([]),
      { provide: ActivatedRoute, useValue: { snapshot: { data: { kind: 'contact' } } } }] }).compileComponents();
    const fixture = TestBed.createComponent(PublicInfoPage); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('in-app complaint system');
    expect(fixture.nativeElement.querySelector('a[routerLink="/complaints"]')).not.toBeNull();
  });
});
