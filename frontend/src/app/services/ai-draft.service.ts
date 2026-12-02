import { Injectable, signal } from '@angular/core';

/** Holds a chef-approved-in-progress draft only in memory until the existing listing form is submitted. */
@Injectable({ providedIn: 'root' })
export class AiDraftService {
  private readonly description = signal('');

  setDescription(value: string): void { this.description.set(value); }

  consumeDescription(): string {
    const value = this.description();
    this.description.set('');
    return value;
  }
}
