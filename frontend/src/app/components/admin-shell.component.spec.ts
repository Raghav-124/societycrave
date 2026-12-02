import { ComponentFixture, TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AdminShellComponent } from './admin-shell.component';
import { AdminAuthService } from '../services/admin-auth.service';
import { AdminConsoleService } from '../services/admin-console.service';
import { ThemeService } from '../services/theme.service';

describe('AdminShellComponent', () => {
  let fixture: ComponentFixture<AdminShellComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AdminShellComponent], providers: [provideRouter([]),
        { provide: AdminAuthService, useValue: { currentAdmin: signal({ username: 'ops', role: 'MARKETPLACE_ADMIN' }), logout: () => of(void 0) } },
        { provide: AdminConsoleService, useValue: { search: () => of({ results: [], identityAvailable: false, marketplaceAvailable: true }) } },
        { provide: ThemeService, useValue: { preference: signal('system'), setPreference: () => undefined } }],
    }).compileComponents();
    fixture = TestBed.createComponent(AdminShellComponent);
    fixture.detectChanges();
  });

  it('shows marketplace navigation without identity or super-admin links', () => {
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Marketplace Admin');
    expect(text).toContain('Home chefs');
    expect(text).not.toContain('Residents');
    expect(text).not.toContain('Admin accounts');
  });
});
