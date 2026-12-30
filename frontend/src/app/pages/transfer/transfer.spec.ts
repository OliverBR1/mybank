import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatIconTestingModule } from '@angular/material/icon/testing';
import { provideRouter } from '@angular/router';
import { CurrentAccount } from '../../shell/current-account';
import { Transfer } from './transfer';

const TRANSFERS = '/api/accounts/me/transfers';
const MARIA = { number: '12345674-1', holderName: 'Maria S.' };

describe('Transfer', () => {
  const reload = vi.fn();
  let fixture: ComponentFixture<Transfer>;
  let http: HttpTestingController;
  let page: HTMLElement;

  beforeEach(async () => {
    reload.mockReset();
    const account = signal({ number: '87654321-4', holderName: 'Ana Souza', balance: 1000 });
    TestBed.configureTestingModule({
      imports: [MatIconTestingModule],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: CurrentAccount, useValue: { account, reload } },
      ],
    });
    fixture = TestBed.createComponent(Transfer);
    http = TestBed.inject(HttpTestingController);
    page = fixture.nativeElement;
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  async function fill(number: string, amount: string): Promise<void> {
    const inputs = page.querySelectorAll('input');
    [number, amount].forEach((value, index) => {
      inputs[index].value = value;
      inputs[index].dispatchEvent(new Event('input'));
    });
    await click('Continuar');
  }

  async function click(label: string): Promise<void> {
    const button = [...page.querySelectorAll('button')].find((b) => b.textContent.includes(label));
    button!.click();
    await fixture.whenStable();
  }

  async function answerRecipient(recipient = MARIA): Promise<void> {
    http.expectOne(`/api/accounts/recipients/${recipient.number}`).flush(recipient);
    await fixture.whenStable();
  }

  /** Fails like a lost connection and returns the key that was sent. */
  async function loseTheAnswer(): Promise<string | null> {
    const call = http.expectOne(TRANSFERS);
    call.error(new ProgressEvent('error'));
    await fixture.whenStable();
    return call.request.headers.get('Idempotency-Key');
  }

  it('shows who will receive the money before sending it', async () => {
    await fill(MARIA.number, '15025');
    await answerRecipient();
    expect(page.textContent).toContain('Maria S.');
    expect(page.textContent).toContain('150.25');

    await click('Confirmar');
    const call = http.expectOne(TRANSFERS);
    expect(call.request.body).toEqual({ destinationNumber: MARIA.number, amount: 150.25 });
    call.flush({
      id: 'receipt-1',
      destinationNumber: MARIA.number,
      recipientName: MARIA.holderName,
      amount: 150.25,
      createdAt: '2026-12-30T12:00:00Z',
    });
    await fixture.whenStable();

    expect(page.textContent).toContain('Transferência feita');
    expect(page.textContent).toContain('receipt-1');
    expect(reload).toHaveBeenCalled();
  });

  it('repeats the key when it does not know whether the money moved', async () => {
    await fill(MARIA.number, '1000');
    await answerRecipient();
    await click('Confirmar');
    const first = await loseTheAnswer();
    expect(page.textContent).toContain('não será feita duas vezes');

    await click('Confirmar');
    expect(await loseTheAnswer()).toBe(first);

    // Going back without changing anything is still the same transfer.
    await click('Alterar');
    await click('Continuar');
    await answerRecipient();
    await click('Confirmar');
    expect(await loseTheAnswer()).toBe(first);

    await click('Alterar');
    await fill(MARIA.number, '2000');
    await answerRecipient();
    await click('Confirmar');
    expect(await loseTheAnswer()).not.toBe(first);
  });

  it('shows why the transfer was refused', async () => {
    await fill(MARIA.number, '1000');
    await answerRecipient();
    await click('Confirmar');
    const refusal = { detail: 'Seu saldo não é suficiente para esta transferência.' };
    http.expectOne(TRANSFERS).flush(refusal, { status: 422, statusText: 'Unprocessable' });
    await fixture.whenStable();

    expect(page.querySelector('[role=alert]')?.textContent).toContain(refusal.detail);
  });

  it('does not go on with an invalid account, the own account or too little balance', async () => {
    await fill('123', '1000');
    const invalid = { detail: 'x', errors: { number: 'Informe um número de conta válido.' } };
    http
      .expectOne('/api/accounts/recipients/123')
      .flush(invalid, { status: 400, statusText: 'Bad Request' });
    await fixture.whenStable();
    expect(page.textContent).toContain('Informe um número de conta válido.');

    await fill('87654321-4', '1000');
    await answerRecipient({ number: '87654321-4', holderName: 'Ana S.' });
    expect(page.textContent).toContain('diferente da sua');

    await fill(MARIA.number, '100001');
    await answerRecipient();
    expect(page.textContent).toContain('saldo não é suficiente');
    expect(page.textContent).not.toContain('Confira antes de enviar');
  });
});
