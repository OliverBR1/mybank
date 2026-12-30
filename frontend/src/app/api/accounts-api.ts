import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export const ACCOUNT_URL = '/api/accounts/me';
export const STATEMENT_URL = '/api/accounts/me/statement';

export interface Account {
  number: string;
  holderName: string;
  balance: number;
}

export interface Recipient {
  number: string;
  /** Partly hidden, such as "Maria S.". */
  holderName: string;
}

export interface Entry {
  id: string;
  type: 'CREDIT' | 'DEBIT';
  reason: 'INITIAL_BALANCE' | 'TRANSFER';
  amount: number;
  /** The other person in a transfer, or null when there is none. */
  counterpartName: string | null;
  createdAt: string;
}

export interface StatementPage {
  items: Entry[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface Receipt {
  id: string;
  destinationNumber: string;
  recipientName: string;
  amount: number;
  createdAt: string;
}

@Injectable({ providedIn: 'root' })
export class AccountsApi {
  private readonly http = inject(HttpClient);

  findRecipient(number: string): Observable<Recipient> {
    return this.http.get<Recipient>(`/api/accounts/recipients/${encodeURIComponent(number)}`);
  }

  /** @param idempotencyKey repeating a call with the same key never moves the money twice */
  transfer(idempotencyKey: string, destinationNumber: string, amount: number): Observable<Receipt> {
    return this.http.post<Receipt>(
      '/api/accounts/me/transfers',
      { destinationNumber, amount },
      { headers: { 'Idempotency-Key': idempotencyKey } },
    );
  }
}
