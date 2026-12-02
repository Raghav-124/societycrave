import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AvatarComponent } from './avatar.component';

describe('AvatarComponent', () => {
  let fixture: ComponentFixture<AvatarComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({ imports: [AvatarComponent] }).compileComponents();
    fixture = TestBed.createComponent(AvatarComponent);
  });

  it('creates initials for one-word, multi-word and Unicode names', () => {
    const avatar = fixture.componentInstance;
    avatar.displayName = 'Raghava';
    expect(avatar.initials()).toBe('R');
    avatar.displayName = 'Ada Lovelace';
    expect(avatar.initials()).toBe('AL');
    avatar.displayName = 'राधा वर्मा';
    expect(avatar.initials()).toBe('राव');
  });

  it('uses a photo by default, falls back after image failure and respects initials preference', () => {
    const avatar = fixture.componentInstance;
    avatar.displayName = 'Taylor Green';
    avatar.photoUrl = '/api/auth/profile-photo';
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('img')).not.toBeNull();
    fixture.nativeElement.querySelector('img').dispatchEvent(new Event('error'));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('img')).toBeNull();
    expect(fixture.nativeElement.querySelector('.initials').textContent.trim()).toBe('TG');
    avatar.imageFailed = false;
    avatar.preference = 'INITIALS';
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('img')).toBeNull();
  });

  it('applies the requested responsive avatar size and accessible description', () => {
    fixture.componentInstance.displayName = 'Meera';
    fixture.componentInstance.size = 56;
    fixture.detectChanges();
    const avatar = fixture.nativeElement.querySelector('.avatar');
    expect(avatar.style.width).toBe('56px');
    expect(avatar.getAttribute('aria-label')).toContain('Initials M');
  });
});
