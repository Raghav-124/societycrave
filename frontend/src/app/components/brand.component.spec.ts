import { afterEach } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { BrandComponent } from './brand.component';

describe('BrandComponent', () => {
  let fixture: ComponentFixture<BrandComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({ imports: [BrandComponent], providers: [provideRouter([])] }).compileComponents();
    fixture = TestBed.createComponent(BrandComponent);
  });

  afterEach(() => {
    fixture?.destroy();
    TestBed.resetTestingModule();
  });

  it('uses the local accessible logo and SocietyCrave wordmark', () => {
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('SocietyCrave');
    expect(fixture.nativeElement.querySelector('img').getAttribute('src')).toBe('/societycrave-logo.svg');
    expect(fixture.nativeElement.querySelector('img').getAttribute('alt')).toBe('');
  });

  it('supports a responsive compact inverse variant with an optional role suffix', () => {
    fixture.componentInstance.compact = true;
    fixture.componentInstance.inverse = true;
    fixture.componentInstance.suffix = 'Admin';
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('a').classList.contains('inverse')).toBe(true);
    expect(fixture.nativeElement.querySelector('.suffix').textContent.trim()).toBe('Admin');
  });
});
