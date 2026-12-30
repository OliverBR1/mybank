import { HttpErrorResponse } from '@angular/common/http';
import { problemOf } from './problem';

function answer(status: number, error: unknown): HttpErrorResponse {
  return new HttpErrorResponse({ status, error });
}

describe('problemOf', () => {
  it('uses the explanation of the service', () => {
    const problem = problemOf(answer(422, { detail: 'Seu saldo não é suficiente.' }));
    expect(problem).toEqual({ message: 'Seu saldo não é suficiente.', errors: {}, refused: true });
  });

  it('keeps the message of each field', () => {
    const errors = { email: 'Informe um e-mail válido.' };
    const problem = problemOf(answer(400, { detail: 'Verifique os campos informados.', errors }));
    expect(problem.message).toBe('Verifique os campos informados.');
    expect(problem.errors).toEqual(errors);
  });

  it('hides technical details', () => {
    expect(problemOf(answer(400, { detail: 'Failed to read request' })).message).toBe(
      'Verifique os dados informados e tente novamente.',
    );
    expect(problemOf(answer(500, { detail: 'NullPointerException' })).message).toContain(
      'Algo deu errado',
    );
    expect(problemOf(answer(502, '<html></html>')).message).toContain('Algo deu errado');
  });

  it('knows when the request may have been carried out', () => {
    expect(problemOf(answer(0, null)).refused).toBe(false);
    expect(problemOf(answer(503, { detail: 'Serviço indisponível.' })).refused).toBe(false);
  });
});
