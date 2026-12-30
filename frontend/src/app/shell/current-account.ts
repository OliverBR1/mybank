import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { retry, throwError, timer } from 'rxjs';
import { ACCOUNT_URL, Account } from '../api/accounts-api';
import { problemOf } from '../api/problem';
import { keepLast } from '../shared/keep-last';

const RETRY_MS = 2000;
const SLOW_AFTER_ATTEMPTS = 15;

/** The account of who is logged in, shared by the pages inside the shell. */
@Injectable()
export class CurrentAccount {
  private readonly http = inject(HttpClient);
  private readonly attempts = signal(0);

  /** The account is opened by an event a moment after the registration. Until then the API answers 404. */
  private readonly resource = rxResource({
    stream: () =>
      this.http.get<Account>(ACCOUNT_URL).pipe(
        retry({
          delay: (error: HttpErrorResponse, attempt) => {
            if (error.status !== 404) {
              return throwError(() => error);
            }
            this.attempts.set(attempt);
            return timer(RETRY_MS);
          },
        }),
      ),
  });

  readonly account = keepLast(() => (this.resource.hasValue() ? this.resource.value() : undefined));
  readonly beingOpened = computed(() => this.attempts() > 0);
  readonly slow = computed(() => this.attempts() >= SLOW_AFTER_ATTEMPTS);
  readonly problem = computed(() => {
    const error = this.resource.error();
    return error && problemOf(error);
  });

  /** Does nothing if it is already loading. */
  reload(): void {
    this.resource.reload();
  }
}
