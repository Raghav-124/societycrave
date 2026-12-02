import { CommonModule } from '@angular/common';
import { Component, EventEmitter, inject, Input, OnDestroy, Output, signal } from '@angular/core';
import { ApiService } from '../services/api.service';
import { AuthService } from '../services/auth.service';
import { AvatarComponent } from './avatar.component';

const MAX_PHOTO_BYTES = 2 * 1024 * 1024;
const ACCEPTED_PHOTO_TYPES = new Set(['image/jpeg', 'image/png', 'image/webp']);

/** Optional-onboarding and profile editor for Identity-owned, authenticated photo operations. */
@Component({
  selector: 'app-profile-photo-editor',
  standalone: true,
  imports: [CommonModule, AvatarComponent],
  template: `
    <section class="photo-editor" [class.onboarding]="optionalStep" aria-labelledby="photo-title">
      <div class="photo-heading">
        <app-avatar [displayName]="auth.currentUser()?.displayName || auth.currentUser()?.email || null"
          [photoUrl]="previewUrl() || auth.currentUser()?.profilePhotoUrl || null"
          [preference]="previewUrl() ? 'AUTO' : auth.currentUser()?.avatarPreference || 'AUTO'" [size]="80" />
        <div><p class="eyebrow">{{ optionalStep ? 'Optional · You can do this later' : 'Profile photo' }}</p>
          <h2 id="photo-title">{{ optionalStep ? 'Add a profile photo' : 'Edit your profile photo' }}</h2>
          <p>{{ optionalStep ? 'A photo helps neighbours recognize you. Your membership is already active either way.' : 'Choose a photo, use your Google photo, or display your initials.' }}</p>
        </div>
      </div>

      <label class="file-picker">Choose JPG, PNG or WebP <input type="file" accept="image/jpeg,image/png,image/webp,.jpg,.jpeg,.png,.webp" (change)="chooseFile($event)" /></label>
      @if (selectedFile()) { <p class="file-name">Preview: {{ selectedFile()?.name }} · {{ selectedFile()?.size | number }} bytes</p> }
      <p class="hint">Maximum 2 MB. Images are resized and stored securely by SocietyCrave.</p>
      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
      @if (success()) { <p class="success" role="status">{{ success() }}</p> }

      <div class="photo-actions">
        <button type="button" class="primary" (click)="upload()" [disabled]="busy() || !selectedFile()">{{ busy() ? 'Saving…' : auth.currentUser()?.hasCustomProfilePhoto ? 'Replace photo' : 'Save photo' }}</button>
        @if (auth.currentUser()?.hasCustomProfilePhoto || auth.currentUser()?.googleProfilePhotoUrl) { <button type="button" (click)="removeCustomPhoto()" [disabled]="busy()">Remove photo and show initials</button> }
        @if (auth.currentUser()?.googleProfilePhotoUrl) { <button type="button" (click)="restoreGooglePhoto()" [disabled]="busy()">Use Google photo</button> }
        <button type="button" (click)="toggleInitials()" [disabled]="busy()">{{ auth.currentUser()?.avatarPreference === 'INITIALS' ? 'Show photo' : 'Show initials instead' }}</button>
        @if (optionalStep) { <button type="button" class="skip" (click)="finish()" [disabled]="busy()">Skip for now</button> }
      </div>
    </section>
  `,
  styles: [`
    :host{display:block}.photo-editor{padding:22px;border:1px solid var(--sc-line);border-radius:16px;background:var(--sc-surface)}.photo-editor.onboarding{border-color:#edcfb8;background:linear-gradient(135deg,#fffaf5,#fff)}.photo-heading{display:flex;align-items:center;gap:16px}.photo-heading h2{margin:.2rem 0}.photo-heading p:last-child,.hint,.file-name{color:var(--sc-muted);font-size:.88rem;line-height:1.5}.eyebrow{margin:0;color:var(--sc-brand);font-size:.75rem;font-weight:750;letter-spacing:.08em;text-transform:uppercase}.file-picker{display:inline-flex;align-items:center;min-height:42px;margin-top:18px;padding:0 14px;border:1px solid var(--sc-line);border-radius:9px;color:var(--sc-brand);font-weight:700;cursor:pointer}.file-picker input{position:absolute;width:1px;height:1px;overflow:hidden;clip:rect(0,0,0,0)}.file-picker:focus-within{outline:3px solid #d99662;outline-offset:2px}.photo-actions{display:flex;flex-wrap:wrap;gap:9px;margin-top:15px}.photo-actions button{min-height:40px;padding:8px 12px;border:1px solid #e7d8cc;border-radius:8px;background:var(--sc-surface);color:var(--sc-brand);font:inherit;font-size:.84rem;font-weight:650;cursor:pointer}.photo-actions button.primary{border-color:var(--sc-brand);background:var(--sc-brand);color:#fff}.photo-actions button:disabled{cursor:wait;opacity:.58}.photo-actions .skip{border-style:dashed}.error{color:var(--sc-danger)}.success{color:var(--sc-community)}@media(max-width:560px){.photo-editor{padding:17px}.photo-heading{align-items:flex-start}.photo-heading h2{font-size:1.2rem}.photo-actions{display:grid;grid-template-columns:1fr 1fr}.photo-actions button{min-height:44px}}
  `],
})
export class ProfilePhotoEditorComponent implements OnDestroy {
  @Input() optionalStep = false;
  @Output() readonly finished = new EventEmitter<void>();

  readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  readonly selectedFile = signal<File | null>(null);
  readonly previewUrl = signal('');
  readonly busy = signal(false);
  readonly error = signal('');
  readonly success = signal('');
  private objectUrl = '';

  chooseFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    this.error.set('');
    this.success.set('');
    this.clearPreview();
    if (!file) { this.selectedFile.set(null); return; }
    if (!ACCEPTED_PHOTO_TYPES.has(file.type)) {
      this.selectedFile.set(null);
      this.error.set('Choose a JPG, PNG or WebP image.');
      input.value = '';
      return;
    }
    if (file.size > MAX_PHOTO_BYTES) {
      this.selectedFile.set(null);
      this.error.set('The selected image is larger than 2 MB.');
      input.value = '';
      return;
    }
    this.selectedFile.set(file);
    if (typeof URL.createObjectURL === 'function') {
      this.objectUrl = URL.createObjectURL(file);
      this.previewUrl.set(this.objectUrl);
    } else {
      // Older embedded browsers can preview with FileReader when object URLs are unavailable.
      const reader = new FileReader();
      reader.onload = () => { if (this.selectedFile() === file) this.previewUrl.set(String(reader.result ?? '')); };
      reader.readAsDataURL(file);
    }
  }

  upload(): void {
    const file = this.selectedFile();
    const owner = this.auth.currentUser();
    if (!file || this.busy() || !owner) return;
    const ownerId = owner.id;
    const sessionVersion = this.auth.sessionVersion();
    this.busy.set(true); this.error.set(''); this.success.set('');
    this.api.uploadProfilePhoto(file).subscribe({
      next: user => {
        if (!this.auth.acceptProfileUpdate(user, ownerId, sessionVersion)) { this.busy.set(false); return; }
        this.busy.set(false); this.selectedFile.set(null); this.clearPreview();
        this.success.set('Your profile photo was saved.');
        if (this.optionalStep) this.finished.emit();
      },
      error: failure => {
        this.busy.set(false);
        this.error.set(failure?.status === 413 ? 'The selected image is larger than 2 MB.' : 'The photo could not be saved. Choose another image or try again.');
      },
    });
  }

  removeCustomPhoto(): void { this.update('remove'); }
  restoreGooglePhoto(): void { this.update('google'); }

  toggleInitials(): void {
    const next = this.auth.currentUser()?.avatarPreference === 'INITIALS' ? 'AUTO' : 'INITIALS';
    if (this.busy()) return;
    const owner = this.auth.currentUser();
    if (!owner) return;
    const sessionVersion = this.auth.sessionVersion();
    this.busy.set(true); this.error.set('');
    this.api.setAvatarPreference(next).subscribe({
      next: user => { if (!this.auth.acceptProfileUpdate(user, owner.id, sessionVersion)) { this.busy.set(false); return; } this.busy.set(false); this.success.set(next === 'INITIALS' ? 'Initials will be shown in place of photos.' : 'Your available profile photo will be shown.'); },
      error: () => { this.busy.set(false); this.error.set('Your photo display preference could not be saved. Please retry.'); },
    });
  }

  finish(): void { if (!this.busy()) this.finished.emit(); }

  ngOnDestroy(): void { this.clearPreview(); }

  private update(action: 'remove' | 'google'): void {
    if (this.busy()) return;
    const owner = this.auth.currentUser();
    if (!owner) return;
    const sessionVersion = this.auth.sessionVersion();
    this.busy.set(true); this.error.set(''); this.success.set('');
    const request = action === 'remove' ? this.api.removeProfilePhoto() : this.api.restoreGoogleProfilePhoto();
    request.subscribe({
      next: user => { if (!this.auth.acceptProfileUpdate(user, owner.id, sessionVersion)) { this.busy.set(false); return; } this.busy.set(false); this.success.set(action === 'remove' ? 'Your custom photo was removed.' : 'Your Google profile photo is restored.'); },
      error: () => { this.busy.set(false); this.error.set('The photo change could not be saved. Please retry.'); },
    });
  }

  private clearPreview(): void {
    if (this.objectUrl) URL.revokeObjectURL(this.objectUrl);
    this.objectUrl = '';
    this.previewUrl.set('');
  }
}
