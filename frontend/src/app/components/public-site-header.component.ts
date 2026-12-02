import { Component, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { BrandComponent } from './brand.component';

/** Shared public navigation keeps informational pages and the landing page consistent. */
@Component({
  selector: 'app-public-site-header',
  standalone: true,
  imports: [RouterLink, BrandComponent],
  template: `
    <a class="skip-link" href="#main-content">Skip to content</a>
    <header class="public-header">
      <a routerLink="/" class="brand-link" aria-label="SocietyCrave home"><app-brand /></a>
      <button class="menu-toggle" type="button" [attr.aria-expanded]="menuOpen()" aria-controls="public-navigation" (click)="menuOpen.update(value => !value)">{{menuOpen() ? 'Close menu' : 'Menu'}}</button>
      <nav id="public-navigation" [class.open]="menuOpen()" aria-label="Public navigation">
        <a routerLink="/" (click)="menuOpen.set(false)">Home</a><a routerLink="/about" (click)="menuOpen.set(false)">About us</a>
        <a routerLink="/how-it-works" (click)="menuOpen.set(false)">How it works</a><a routerLink="/contact" (click)="menuOpen.set(false)">Contact us</a>
        <a routerLink="/chef" (click)="menuOpen.set(false)">Become a chef</a><a class="sign-in" routerLink="/login" (click)="menuOpen.set(false)">Log in</a>
        <a class="sign-up" routerLink="/signup" (click)="menuOpen.set(false)">Sign up</a>
      </nav>
    </header>
  `,
  styles: [`
    :host{display:block}.skip-link{position:fixed;top:-60px;left:12px;z-index:100;padding:10px 14px;border-radius:8px;background:var(--sc-surface);color:var(--sc-brand);box-shadow:var(--sc-shadow)}.skip-link:focus{top:10px}.public-header{width:min(1480px,calc(100% - 48px));min-height:76px;margin:auto;display:flex;align-items:center;justify-content:space-between;gap:24px}.brand-link{display:inline-flex;flex:0 0 auto}.public-header nav{display:flex;align-items:center;gap:clamp(12px,2vw,30px)}.public-header nav a{color:var(--sc-ink);font-size:.88rem;font-weight:650}.public-header nav .sign-in{color:var(--sc-brand)}.public-header nav .sign-up{padding:10px 16px;border-radius:9px;background:var(--sc-brand);color:#fff}.menu-toggle{display:none;border:1px solid var(--sc-line);border-radius:8px;background:var(--sc-surface);color:var(--sc-ink);padding:9px 12px;font:inherit}@media(max-width:800px){.public-header{width:calc(100% - 32px);min-height:68px;position:relative}.menu-toggle{display:block;margin-left:auto}.public-header nav{display:none;position:absolute;z-index:30;top:62px;left:0;right:0;padding:12px;border:1px solid var(--sc-line);border-radius:12px;background:var(--sc-surface);box-shadow:var(--sc-shadow);align-items:stretch;gap:4px}.public-header nav.open{display:grid}.public-header nav a{padding:11px}.public-header nav .sign-up{text-align:center}}
  `],
})
export class PublicSiteHeaderComponent { readonly menuOpen = signal(false); }
