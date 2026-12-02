import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { BrandComponent } from './brand.component';

/** Public links use real informational routes and the existing authenticated support flow. */
@Component({
  selector: 'app-public-site-footer',
  standalone: true,
  imports: [RouterLink, BrandComponent],
  template: `
    <footer class="site-footer"><div class="footer-main">
      <div class="footer-brand"><app-brand /><p>Homemade food. Local chefs. Connected communities.</p></div>
      <div><h2>Quick links</h2><a routerLink="/">Home</a><a routerLink="/about">About us</a><a routerLink="/how-it-works">How it works</a><a routerLink="/chef">Become a chef</a></div>
      <div><h2>Support</h2><a routerLink="/contact">Contact us</a><a routerLink="/faqs">FAQs</a><a routerLink="/contact">Help and support</a></div>
      <div><h2>Legal</h2><a routerLink="/privacy">Privacy policy</a><a routerLink="/terms">Terms and conditions</a><a routerLink="/cancellation-refund">Cancellation and refund policy</a></div>
    </div><div class="copyright">© {{year}} SocietyCrave. All rights reserved.</div></footer>
  `,
  styles: [`:host{display:block}.site-footer{margin-top:60px;padding:42px max(24px,calc((100vw - 1480px)/2));background:var(--sc-surface);border-top:1px solid var(--sc-line)}.footer-main{display:grid;grid-template-columns:1.5fr repeat(3,1fr);gap:30px}.footer-brand p{max-width:260px;color:var(--sc-muted);line-height:1.6}.site-footer h2{margin:4px 0 13px;font-size:.9rem}.site-footer a{display:block;width:fit-content;margin:9px 0;color:var(--sc-muted);font-size:.84rem}.site-footer a:hover{color:var(--sc-brand)}.copyright{margin-top:30px;padding-top:16px;border-top:1px solid var(--sc-line);color:var(--sc-muted);font-size:.78rem}@media(max-width:720px){.footer-main{grid-template-columns:repeat(2,minmax(0,1fr));gap:22px}.footer-brand{grid-column:1/-1}}@media(max-width:420px){.footer-main{grid-template-columns:1fr}.footer-brand{grid-column:auto}.site-footer{padding:30px 20px}}`],
})
export class PublicSiteFooterComponent { readonly year = new Date().getFullYear(); }
