import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { ApiService } from '../services/api.service';
import { AuthService } from '../services/auth.service';
import { ProfilePhotoEditorComponent } from './profile-photo-editor.component';

describe('ProfilePhotoEditorComponent', () => {
  let fixture: ComponentFixture<ProfilePhotoEditorComponent>;
  const user = { id: 'resident-1', email: 'resident@example.com', displayName: 'Resident', role: 'RESIDENT' as const, profilePhotoUrl: null, avatarPreference: 'AUTO' as const, hasCustomProfilePhoto: false, onboardingStatus: 'ACTIVE_MEMBERSHIP' as const };
  const auth = {
    currentUser: signal(user), sessionVersion: signal(2),
    acceptProfileUpdate: vi.fn(() => true),
  };
  const api = {
    uploadProfilePhoto: vi.fn(() => of(user)), removeProfilePhoto: vi.fn(() => of(user)),
    restoreGoogleProfilePhoto: vi.fn(() => of(user)), setAvatarPreference: vi.fn(() => of(user)),
  };

  beforeEach(async () => {
    auth.currentUser.set(user);
    auth.sessionVersion.set(2);
    api.uploadProfilePhoto.mockReset().mockReturnValue(of(user));
    api.removeProfilePhoto.mockReset().mockReturnValue(of(user));
    api.restoreGoogleProfilePhoto.mockReset().mockReturnValue(of(user));
    api.setAvatarPreference.mockReset().mockReturnValue(of(user));
    await TestBed.configureTestingModule({
      imports: [ProfilePhotoEditorComponent],
      providers: [{ provide: AuthService, useValue: auth }, { provide: ApiService, useValue: api }],
    }).compileComponents();
    fixture = TestBed.createComponent(ProfilePhotoEditorComponent);
  });

  it('offers a visible skip action on the optional onboarding photo step', () => {
    fixture.componentInstance.optionalStep = true;
    fixture.detectChanges();
    const finish = vi.spyOn(fixture.componentInstance.finished, 'emit');
    const skip = Array.from(fixture.nativeElement.querySelectorAll('button') as NodeListOf<HTMLButtonElement>).find(button => button.textContent?.includes('Skip for now'));
    expect(skip).toBeDefined();
    skip?.click();
    expect(finish).toHaveBeenCalledOnce();
  });

  it('rejects unsupported content types and files above the client size limit', () => {
    const input = fixture.nativeElement.querySelector('input[type=file]') as HTMLInputElement;
    Object.defineProperty(input, 'files', { configurable: true, value: [new File(['x'], 'bad.svg', { type: 'image/svg+xml' })] });
    input.dispatchEvent(new Event('change'));
    expect(fixture.componentInstance.error()).toContain('JPG, PNG or WebP');
    Object.defineProperty(input, 'files', { configurable: true, value: [new File([new Uint8Array(2 * 1024 * 1024 + 1)], 'large.png', { type: 'image/png' })] });
    input.dispatchEvent(new Event('change'));
    expect(fixture.componentInstance.error()).toContain('larger than 2 MB');
    expect(api.uploadProfilePhoto).not.toHaveBeenCalled();
  });

  it('prevents duplicate uploads and updates the current session only after a server response', () => {
    const request = new Subject<typeof user>();
    api.uploadProfilePhoto.mockReturnValue(request.asObservable());
    const component = fixture.componentInstance;
    const file = new File(['valid client-side selection'], 'resident.png', { type: 'image/png' });
    const input = fixture.nativeElement.querySelector('input[type=file]') as HTMLInputElement;
    Object.defineProperty(input, 'files', { configurable: true, value: [file] });
    input.dispatchEvent(new Event('change'));

    component.upload();
    component.upload();
    expect(api.uploadProfilePhoto).toHaveBeenCalledTimes(1);
    expect(component.busy()).toBe(true);
    request.next(user);
    request.complete();
    expect(auth.acceptProfileUpdate).toHaveBeenCalledWith(user, 'resident-1', 2);
    expect(component.busy()).toBe(false);
  });

  it('keeps a retryable error when the server rejects a selected photo', () => {
    api.uploadProfilePhoto.mockReturnValue(throwError(() => ({ status: 400 })));
    const component = fixture.componentInstance;
    const file = new File(['content'], 'resident.jpg', { type: 'image/jpeg' });
    const input = fixture.nativeElement.querySelector('input[type=file]') as HTMLInputElement;
    Object.defineProperty(input, 'files', { configurable: true, value: [file] });
    input.dispatchEvent(new Event('change'));
    component.upload();
    expect(component.error()).toContain('could not be saved');
    expect(component.selectedFile()).toBe(file);
    expect(component.busy()).toBe(false);
  });
});
