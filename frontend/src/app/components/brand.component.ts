import { Component, Input } from '@angular/core';
import { RouterLink } from '@angular/router';

/** Reuses SocietyCrave's locally hosted identity mark and wordmark across application surfaces. */
@Component({
  selector: 'app-brand',
  standalone: true,
  imports: [RouterLink],
  template: `
    <a class="brand-link" [class.inverse]="inverse" [class.compact]="compact"
      [routerLink]="link" [attr.aria-label]="ariaLabel">
      <img src="/societycrave-logo.svg" alt="" width="40" height="40" />
      <span class="wordmark">SocietyCrave</span>
      @if (suffix) { <span class="suffix">{{ suffix }}</span> }
    </a>
  `,
  styles: [`
    :host{display:inline-flex;min-width:0}.brand-link{display:inline-flex;align-items:center;gap:.65rem;color:var(--sc-brand);text-decoration:none;font-size:1.08rem;font-weight:800;letter-spacing:-.025em;white-space:nowrap}.brand-link img{display:block;width:clamp(30px,3.2vw,42px);height:auto;aspect-ratio:1;flex:none}.brand-link.inverse{color:#fff}.brand-link.compact{font-size:.98rem;gap:.5rem}.brand-link.compact img{width:32px}.suffix{padding-left:.65rem;border-left:1px solid currentColor;font-size:.78em;font-weight:650;opacity:.82}@media(max-width:520px){.brand-link{font-size:.95rem;gap:.45rem}.brand-link img{width:32px}.brand-link.compact .wordmark{font-size:.92rem}}
  `],
})
export class BrandComponent {
  @Input() link = '/';
  @Input() inverse = false;
  @Input() compact = false;
  @Input() suffix = '';
  @Input() ariaLabel = 'SocietyCrave home';
}
