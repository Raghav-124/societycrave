import { ApplicationConfig, inject, provideAppInitializer, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter } from '@angular/router';
import { provideHttpClient, withXsrfConfiguration } from '@angular/common/http';
import { routes } from './app.routes';
import { AuthService } from './services/auth.service';
import { ThemeService } from './services/theme.service';

export const appConfig: ApplicationConfig = {
  providers: [
    // Resolve the existing OAuth session before initial routing; Angular reads the CSRF cookie, never the access token.
    provideAppInitializer(() => inject(AuthService).initialize()),
    provideAppInitializer(() => inject(ThemeService).initialize()),
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    provideHttpClient(withXsrfConfiguration({
      cookieName: 'SC-XSRF-TOKEN',
      headerName: 'X-XSRF-TOKEN'
    }))
  ]
};
