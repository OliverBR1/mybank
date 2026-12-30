import { DATE_PIPE_DEFAULT_OPTIONS, registerLocaleData } from '@angular/common';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import localePt from '@angular/common/locales/pt';
import {
  ApplicationConfig,
  DEFAULT_CURRENCY_CODE,
  LOCALE_ID,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { MatIconRegistry } from '@angular/material/icon';
import { DomSanitizer } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { routes } from './app.routes';
import { sessionInterceptor } from './api/session';

registerLocaleData(localePt);

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    // Angular already copies the XSRF-TOKEN cookie to the X-XSRF-TOKEN header, as the gateway expects.
    provideHttpClient(withInterceptors([sessionInterceptor])),
    { provide: LOCALE_ID, useValue: 'pt-BR' },
    { provide: DEFAULT_CURRENCY_CODE, useValue: 'BRL' },
    // Brasília time wherever the person is, like the days of the statement filter.
    { provide: DATE_PIPE_DEFAULT_OPTIONS, useValue: { timezone: '-0300' } },
    provideAppInitializer(() => {
      const sanitizer = inject(DomSanitizer);
      // The files are chosen in the "assets" of angular.json.
      inject(MatIconRegistry).addSvgIconResolver((name) =>
        sanitizer.bypassSecurityTrustResourceUrl(`/icons/${name}.svg`),
      );
    }),
  ],
};
