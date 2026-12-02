import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { AuthService } from '../services/auth.service';
import { CallbackPage } from './callback.page';

describe('CallbackPage', () => {
  let fixture: ComponentFixture<CallbackPage>;
  const auth = { currentUser: signal({ id: '1', email: 'person@example.com', displayName: 'Person', onboardingStatus: 'ACTIVE_MEMBERSHIP' as const }) };

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [CallbackPage],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: auth },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: new URLSearchParams() } } }
      ]
    });
    fixture = TestBed.createComponent(CallbackPage);
  });

  it('uses the session already verified by the application initializer after OAuth redirect', () => {
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('You are signed in.');
  });
});
