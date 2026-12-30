import { HttpRequest, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatIconTestingModule } from '@angular/material/icon/testing';
import { Entry, STATEMENT_URL } from '../../api/accounts-api';
import { Statement } from './statement';

const ENTRY: Entry = {
  id: '1',
  type: 'DEBIT',
  reason: 'TRANSFER',
  amount: 10,
  counterpartName: 'Maria S.',
  createdAt: '2026-12-30T01:00:00Z',
};

describe('Statement', () => {
  let fixture: ComponentFixture<Statement>;
  let http: HttpTestingController;
  let page: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [MatIconTestingModule],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    fixture = TestBed.createComponent(Statement);
    http = TestBed.inject(HttpTestingController);
    page = fixture.nativeElement;
    TestBed.tick();
  });

  afterEach(() => http.verify());

  /** Answers the only pending call and returns its parameters. */
  async function answer(items: Entry[], totalItems: number): Promise<string> {
    TestBed.tick();
    const call = http.expectOne((request: HttpRequest<unknown>) => request.url === STATEMENT_URL);
    const pageIndex = Number(call.request.params.get('page'));
    call.flush({ items, page: pageIndex, size: 20, totalItems, totalPages: 1 });
    await fixture.whenStable();
    return call.request.params.toString();
  }

  it('goes through the pages and starts again when the period changes', async () => {
    expect(await answer([ENTRY], 45)).toBe('page=0&size=20');
    expect(page.textContent).toContain('Transferência para Maria S.');
    expect(page.textContent).toContain('1 – 20 de 45');

    page.querySelector<HTMLButtonElement>('[aria-label="Próxima página"]')!.click();
    expect(await answer([ENTRY], 45)).toBe('page=1&size=20');
    expect(page.textContent).toContain('21 – 40 de 45');

    const from = page.querySelector<HTMLInputElement>('[formControlName=from]')!;
    from.value = '2026-12-01';
    from.dispatchEvent(new Event('input'));
    page.querySelector('form')!.dispatchEvent(new Event('submit'));
    expect(await answer([], 0)).toBe('from=2026-12-01&page=0&size=20');
    expect(page.textContent).toContain('Nenhuma movimentação neste período.');
  });

  it('explains an invalid period', async () => {
    const errors = { from: 'A data inicial não pode ser depois da final.' };
    http
      .expectOne((request: HttpRequest<unknown>) => request.url === STATEMENT_URL)
      .flush({ detail: 'Verifique.', errors }, { status: 400, statusText: 'Bad Request' });
    await fixture.whenStable();

    expect(page.querySelector('[role=alert]')?.textContent).toContain(errors.from);
  });
});
