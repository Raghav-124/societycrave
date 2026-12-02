import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { HomePage } from './home.page';

describe('HomePage public website', () => {
  let fixture: ComponentFixture<HomePage>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [HomePage],
      providers: [provideRouter([])]
    }).compileComponents();

    fixture = TestBed.createComponent(HomePage);
    fixture.detectChanges();
  });

  it('provides real public navigation and customer sign-in links', () => {
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Home');
    expect(text).toContain('About us');
    expect(text).toContain('How it works');
    expect(text).toContain('Contact us');
    expect(text).toContain('Log in');
    expect(text).toContain('Sign up');
    expect(text).toContain('Homemade food. Local chefs. Connected communities.');
    expect(fixture.nativeElement.querySelector('a.skip-link[href="#main-content"]')).not.toBeNull();
  });

  it('explains society pickup and includes the shared public footer', () => {
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('collect within your society');
    expect(text).toContain('Browse FAQs');
    expect(fixture.nativeElement.querySelector('app-public-site-footer')).not.toBeNull();
  });

  it('groups support actions so they can stack without colliding on mobile', () => {
    const actions = fixture.nativeElement.querySelector('.support-actions');
    expect(actions?.querySelector('a[href="/faqs"]')?.textContent).toContain('Browse FAQs');
    expect(actions?.querySelector('a[href="/contact"]')?.textContent).toContain('Contact and support');
  });
});
