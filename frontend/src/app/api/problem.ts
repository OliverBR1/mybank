import { HttpErrorResponse } from '@angular/common/http';

/** What went wrong, ready to be shown. */
export interface Problem {
  message: string;
  /** Message of each invalid field. */
  errors: Record<string, string>;
  /** Whether the API refused the request. Otherwise it may have been carried out without us knowing. */
  refused: boolean;
}

/** The services explain their errors in Portuguese. Anything else gets a message of our own. */
export function problemOf(error: unknown): Problem {
  const response = error instanceof HttpErrorResponse ? error : undefined;
  const status = response?.status ?? 0;
  const errors: Record<string, string> = response?.error?.errors ?? {};
  return {
    message: messageOf(status, response?.error?.detail, errors),
    errors,
    refused: status >= 400 && status < 500,
  };
}

function messageOf(status: number, detail: unknown, errors: Record<string, string>): string {
  if (status === 0) {
    return 'Não foi possível falar com o MyBank. Confira sua conexão e tente novamente.';
  }
  if (status === 400 && Object.keys(errors).length === 0) {
    // Comes from the framework, in English, when it cannot even read the request.
    return 'Verifique os dados informados e tente novamente.';
  }
  if (typeof detail === 'string' && (status < 500 || status === 503)) {
    return detail;
  }
  return 'Algo deu errado do nosso lado. Tente novamente em instantes.';
}
