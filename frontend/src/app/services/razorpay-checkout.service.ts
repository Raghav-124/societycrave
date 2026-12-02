import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';

export interface RazorpayPaymentResponse {
  razorpay_order_id: string;
  razorpay_payment_id: string;
  razorpay_signature: string;
}

export interface RazorpayCheckoutOptions {
  key: string;
  amount: number;
  currency: string;
  name: string;
  description: string;
  order_id: string;
  handler: (response: RazorpayPaymentResponse) => void;
  onPaymentFailed?: () => void;
  modal?: { ondismiss?: () => void };
}

interface RazorpayInstance {
  open(): void;
  on?(event: string, handler: () => void): void;
}

interface RazorpayConstructor {
  new (options: RazorpayCheckoutOptions): RazorpayInstance;
}

type RazorpayWindow = Window & { Razorpay?: RazorpayConstructor };

/** Loads the provider checkout script once; the server still verifies every payment callback. */
@Injectable({ providedIn: 'root' })
export class RazorpayCheckoutService {
  private readonly document = inject(DOCUMENT);
  private loadRequest: Promise<RazorpayConstructor> | null = null;

  open(options: RazorpayCheckoutOptions): Promise<void> {
    return this.load().then(Razorpay => {
      const checkout = new Razorpay(options);
      if (options.onPaymentFailed && checkout.on) {
        checkout.on('payment.failed', options.onPaymentFailed);
      }
      checkout.open();
    });
  }

  private load(): Promise<RazorpayConstructor> {
    const browserWindow = this.document.defaultView as RazorpayWindow | null;
    if (browserWindow?.Razorpay) return Promise.resolve(browserWindow.Razorpay);
    if (this.loadRequest) return this.loadRequest;

    this.loadRequest = new Promise<RazorpayConstructor>((resolve, reject) => {
      const existing = this.document.getElementById('razorpay-checkout-script') as HTMLScriptElement | null;
      if (existing) {
        existing.addEventListener('load', () => this.resolveLoaded(resolve, reject), { once: true });
        existing.addEventListener('error', () => reject(new Error('Razorpay checkout could not be loaded')), { once: true });
        return;
      }
      const script = this.document.createElement('script');
      script.id = 'razorpay-checkout-script';
      script.src = 'https://checkout.razorpay.com/v1/checkout.js';
      script.async = true;
      script.addEventListener('load', () => this.resolveLoaded(resolve, reject), { once: true });
      script.addEventListener('error', () => reject(new Error('Razorpay checkout could not be loaded')), { once: true });
      this.document.head.appendChild(script);
    }).catch(error => {
      this.loadRequest = null;
      throw error;
    });
    return this.loadRequest;
  }

  private resolveLoaded(
    resolve: (value: RazorpayConstructor | PromiseLike<RazorpayConstructor>) => void,
    reject: (reason?: unknown) => void,
  ): void {
    const browserWindow = this.document.defaultView as RazorpayWindow | null;
    if (browserWindow?.Razorpay) resolve(browserWindow.Razorpay);
    else reject(new Error('Razorpay checkout loaded without an SDK'));
  }
}
