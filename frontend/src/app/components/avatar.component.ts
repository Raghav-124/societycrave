import { CommonModule } from '@angular/common';
import { Component, Input, OnChanges } from '@angular/core';
import { AvatarPreference } from '../services/auth.service';

/** Displays the Identity API's effective photo, or resilient Unicode-aware initials. */
@Component({
  selector: 'app-avatar',
  standalone: true,
  imports: [CommonModule],
  template: `
    <span class="avatar" [style.width.px]="size" [style.height.px]="size"
      [attr.role]="'img'" [attr.aria-label]="accessibleLabel || fallbackLabel()">
      @if (showPhoto()) { <img [src]="photoUrl!" alt="" (error)="imageFailed = true" /> }
      @else { <span class="initials" aria-hidden="true">{{ initials() }}</span> }
    </span>
  `,
  styles: [`
    :host{display:inline-flex;flex:none;vertical-align:middle}.avatar{display:grid;place-items:center;overflow:hidden;border-radius:50%;background:#f3d9c8;color:var(--sc-brand);font-size:clamp(.72rem,2.5vw,1rem);font-weight:800;line-height:1;letter-spacing:.02em}.avatar img{display:block;width:100%;height:100%;object-fit:cover}.initials{max-width:100%;overflow:hidden}
  `],
})
export class AvatarComponent implements OnChanges {
  @Input() displayName: string | null = null;
  @Input() photoUrl: string | null = null;
  @Input() preference: AvatarPreference = 'AUTO';
  @Input() size = 40;
  @Input() accessibleLabel = '';
  imageFailed = false;

  ngOnChanges(): void { this.imageFailed = false; }

  showPhoto(): boolean { return this.preference !== 'INITIALS' && !!this.photoUrl && !this.imageFailed; }

  initials(): string {
    const words = (this.displayName ?? '').trim().split(/\s+/u).filter(Boolean);
    if (!words.length) return 'S';
    const first = this.graphemes(words[0])[0] ?? 'S';
    if (words.length === 1) return first.toLocaleUpperCase();
    const last = this.graphemes(words[words.length - 1])[0] ?? '';
    return `${first}${last}`.toLocaleUpperCase();
  }

  fallbackLabel(): string {
    return this.showPhoto() ? `Profile photo for ${this.displayName || 'SocietyCrave member'}`
      : `Initials ${this.initials()} for ${this.displayName || 'SocietyCrave member'}`;
  }

  private graphemes(value: string): string[] {
    if (typeof Intl.Segmenter === 'function') {
      return Array.from(new Intl.Segmenter(undefined, { granularity: 'grapheme' }).segment(value), item => item.segment);
    }
    return Array.from(value);
  }
}
