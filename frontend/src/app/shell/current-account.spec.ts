import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ACCOUNT_URL } from '../api/accounts-api';
import { CurrentAccount } from './current-account';

const ACCOUNT = { number: '12345674-1', holderName: 'Ana Souza', balance: 1000 };

describe('CurrentAccount', () => {
  let http: HttpTestingController;
  let current: CurrentAccount;

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      providers: [CurrentAccount, provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    current = TestBed.inject(CurrentAccount);
    TestBed.tick();
  });

  afterEach(() => vi.useRealTimers());

  async function answer(status: number, body: object | null): Promise<void> {
    http.expectOne(ACCOUNT_URL).flush(body, { status, statusText: 'status' });
    await vi.advanceTimersByTimeAsync(0);
    TestBed.tick();
  }

  it('keeps asking while the account is being opened', async () => {
    await answer(404, null);
    expect(current.beingOpened()).toBe(true);
    expect(current.problem()).toBeUndefined();

    await vi.advanceTimersByTimeAsync(2000);
    await answer(200, ACCOUNT);

    expect(current.account()).toEqual(ACCOUNT);
  });

  it('says when it is taking too long', async () => {
    for (let attempt = 0; attempt < 15; attempt++) {
      expect(current.slow()).toBe(false);
      await answer(404, null);
      await vi.advanceTimersByTimeAsync(2000);
    }
    expect(current.slow()).toBe(true);
  });

  it('keeps showing the account when an update fails', async () => {
    await answer(200, ACCOUNT);
    // The screen is showing it.
    expect(current.account()).toEqual(ACCOUNT);
    current.reload();
    TestBed.tick();
    await answer(503, { detail: 'Serviço indisponível no momento.' });

    expect(current.problem()?.message).toBe('Serviço indisponível no momento.');
    expect(current.account()).toEqual(ACCOUNT);
  });
});
