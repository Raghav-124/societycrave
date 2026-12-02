import { CommonModule } from '@angular/common';
import { Component, ElementRef, EventEmitter, Input, OnDestroy, Output, ViewChild, signal } from '@angular/core';

/** Offers a device upload and local preview; server-side processing remains authoritative. */
@Component({
  selector: 'app-image-picker',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="image-picker">
      <label class="file-label">{{ label }}
        <input #fileInput type="file" accept="image/jpeg,image/png,image/webp" (change)="selectFile($event)" [attr.aria-label]="label" />
      </label>
      @if (preview() || (existingUrl && !removedExisting())) {
        <img class="preview" [src]="preview() || existingUrl" [alt]="alt" (error)="imageFailed.set(true)" [hidden]="imageFailed()" />
        @if (imageFailed()) { <p class="fallback">Image preview is unavailable.</p> }
      } @else { <div class="fallback" aria-hidden="true">{{ fallback }}</div> }
      @if (selected()) { <p class="file-name">Selected: {{ selected()?.name }}</p> }
      <button type="button" class="clear" (click)="clear()">{{ selected() || existingUrl ? 'Remove image' : 'Clear selection' }}</button>
      <small>JPG, PNG or static WebP · up to 2 MiB</small>
      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
    </div>
  `,
  styles: [`
    :host{display:block;min-width:0}.image-picker{display:grid;justify-items:start;gap:8px;padding:14px;border:1px dashed var(--sc-line);border-radius:14px;background:var(--sc-surface-soft);color:var(--sc-ink)}.file-label{display:grid;gap:8px;font-weight:700}.file-label input{max-width:100%;font:inherit}.preview{width:min(100%,280px);height:170px;object-fit:cover;border-radius:12px;background:var(--sc-surface)}.fallback{display:grid;place-items:center;width:min(100%,280px);height:120px;margin:0;border-radius:12px;background:var(--sc-accent-soft);color:var(--sc-brand);font-size:1.5rem}.file-name,small{margin:0;color:var(--sc-muted);font-size:.8rem}.clear{padding:8px 12px;border:1px solid var(--sc-line);border-radius:8px;background:var(--sc-surface);color:var(--sc-brand);font:inherit;cursor:pointer}.error{color:var(--sc-danger)}
  `],
})
export class ImagePickerComponent implements OnDestroy {
  @Input() label = 'Food photo';
  @Input() alt = 'Selected image preview';
  @Input() fallback = 'Photo optional';
  private existingPhotoUrl: string | null = null;
  @Input() set existingUrl(value: string | null) { this.existingPhotoUrl = value; this.removedExisting.set(false); }
  get existingUrl(): string | null { return this.existingPhotoUrl; }
  @Output() selectedChange = new EventEmitter<File | null>();
  @ViewChild('fileInput') private fileInput?: ElementRef<HTMLInputElement>;
  readonly selected = signal<File | null>(null);
  readonly preview = signal<string | null>(null);
  readonly error = signal('');
  readonly imageFailed = signal(false);
  readonly removedExisting = signal(false);
  private objectUrl: string | null = null;

  /** Enforces the browser-side size/type hint and emits the original file for server verification. */
  selectFile(event: Event): void {
    const input = event.target;
    if (!(input instanceof HTMLInputElement)) return;
    const file = input.files?.[0];
    if (!file) return;
    if (file.size > 2 * 1024 * 1024 || !['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
      this.error.set('Choose a JPG, PNG or WebP image up to 2 MiB.'); input.value = ''; return;
    }
    this.releasePreview();
    this.imageFailed.set(false);
    this.error.set('');
    this.selected.set(file);
    this.objectUrl = URL.createObjectURL(file);
    this.preview.set(this.objectUrl);
    this.selectedChange.emit(file);
  }

  clear(): void {
    this.selected.set(null); this.error.set(''); this.releasePreview(); this.selectedChange.emit(null);
    this.removedExisting.set(true);
    if (this.fileInput) this.fileInput.nativeElement.value = '';
  }

  ngOnDestroy(): void { this.releasePreview(); }

  private releasePreview(): void {
    if (this.objectUrl) URL.revokeObjectURL(this.objectUrl);
    this.objectUrl = null; this.preview.set(null);
  }
}
