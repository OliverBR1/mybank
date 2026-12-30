import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatIconTestingModule } from '@angular/material/icon/testing';
import { provideRouter } from '@angular/router';
import { Register } from './register';

const ANA = {
  name: 'Ana Souza',
  email: 'ana@mybank.test',
  document: '52998224725',
  birthDate: '1990-05-20',
  password: 'uma-boa-senha',
};

describe('Register', () => {
  let fixture: ComponentFixture<Register>;
  let http: HttpTestingController;
  let page: HTMLElement;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [MatIconTestingModule],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    fixture = TestBed.createComponent(Register);
    http = TestBed.inject(HttpTestingController);
    page = fixture.nativeElement;
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  async function submit(values: Partial<typeof ANA>): Promise<void> {
    for (const [field, value] of Object.entries(values)) {
      const input = page.querySelector<HTMLInputElement>(`[formControlName=${field}]`)!;
      input.value = value;
      input.dispatchEvent(new Event('input'));
    }
    page.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  it('asks for the missing fields without calling the API', async () => {
    await submit({ name: 'Ana Souza' });

    expect(page.querySelectorAll('mat-error')).toHaveLength(4);
  });

  it('shows the errors of the service on their fields until they change', async () => {
    await submit(ANA);
    const errors = { document: 'Informe um CPF válido.' };
    http
      .expectOne('/api/users')
      .flush({ detail: 'Verifique os campos.', errors }, { status: 400, statusText: 'Bad' });
    await fixture.whenStable();
    expect(page.querySelector('mat-error')?.textContent).toBe('Informe um CPF válido.');

    await submit({ document: '11144477735' });
    http.expectOne('/api/users').flush({});
    await fixture.whenStable();

    expect(page.textContent).toContain('Cadastro feito');
    expect(page.textContent).toContain('ana@mybank.test');
  });
});
