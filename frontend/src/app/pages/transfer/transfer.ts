import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButton } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIcon } from '@angular/material/icon';
import { MatInput } from '@angular/material/input';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { AccountsApi, Receipt, Recipient } from '../../api/accounts-api';
import { problemOf } from '../../api/problem';
import { FocusOnShow } from '../../shared/focus-on-show';
import { errorText, showServerErrors } from '../../shared/form-errors';
import { MoneyInput } from '../../shared/money-input';
import { Notice } from '../../shared/notice';
import { CurrentAccount } from '../../shell/current-account';

/** What the person confirms before the money moves. */
interface Order {
  recipient: Recipient;
  cents: number;
  idempotencyKey: string;
}

@Component({
  selector: 'app-transfer',
  imports: [
    FocusOnShow,
    CurrencyPipe,
    DatePipe,
    MatButton,
    MatFormFieldModule,
    MatIcon,
    MatInput,
    MoneyInput,
    Notice,
    ReactiveFormsModule,
    RouterLink,
  ],
  templateUrl: './transfer.html',
  styleUrl: './transfer.scss',
})
export class Transfer {
  private readonly api = inject(AccountsApi);
  private readonly current = inject(CurrentAccount);

  protected readonly errorText = errorText;
  protected readonly account = this.current.account;
  protected readonly form = inject(FormBuilder).group({
    destinationNumber: ['', { nonNullable: true, validators: Validators.required }],
    amount: new FormControl<number | null>(null, Validators.required),
  });

  private readonly order = signal<Order | undefined>(undefined);
  private readonly reviewing = signal(false);
  protected readonly review = computed(() => (this.reviewing() ? this.order() : undefined));
  protected readonly receipt = signal<Receipt | undefined>(undefined);
  protected readonly sending = signal(false);
  protected readonly problem = signal('');

  /** Finds out who will receive the money, for the person to confirm. */
  protected continue(): void {
    const { destinationNumber, amount: cents } = this.form.getRawValue();
    if (this.form.invalid || cents === null || this.sending()) {
      return;
    }
    this.start();
    this.api
      .findRecipient(destinationNumber!.trim())
      .pipe(finalize(() => this.finish()))
      .subscribe({
        next: (recipient) => this.prepare(recipient, cents),
        error: (error: unknown) => {
          const { message, errors } = problemOf(error);
          if (errors['number']) {
            showServerErrors(this.form, { destinationNumber: errors['number'] });
          } else {
            this.problem.set(message);
          }
        },
      });
  }

  protected confirm(): void {
    const order = this.review();
    if (!order || this.sending()) {
      return;
    }
    this.start();
    this.api
      .transfer(order.idempotencyKey, order.recipient.number, order.cents / 100)
      .pipe(finalize(() => this.finish()))
      .subscribe({
        next: (receipt) => {
          this.receipt.set(receipt);
          this.order.set(undefined);
          this.current.reload();
        },
        error: (error: unknown) => {
          const { message, refused } = problemOf(error);
          this.problem.set(
            refused
              ? message
              : 'Não recebemos a confirmação. Tente novamente: a transferência não será feita duas vezes.',
          );
        },
      });
  }

  protected edit(): void {
    this.problem.set('');
    this.reviewing.set(false);
  }

  protected startOver(): void {
    this.form.reset();
    this.receipt.set(undefined);
    this.edit();
  }

  /** These two checks only save a trip. The service decides. */
  private prepare(recipient: Recipient, cents: number): void {
    const account = this.account();
    if (recipient.number === account?.number) {
      const message = 'Escolha uma conta de destino diferente da sua.';
      showServerErrors(this.form, { destinationNumber: message });
      return;
    }
    if (account && cents > Math.round(account.balance * 100)) {
      showServerErrors(this.form, {
        amount: 'Seu saldo não é suficiente para esta transferência.',
      });
      return;
    }
    // The previous attempt may have gone through without an answer. While the transfer is the same, so is the key.
    const previous = this.order();
    const same = previous?.recipient.number === recipient.number && previous.cents === cents;
    this.order.set({
      recipient,
      cents,
      idempotencyKey: same ? previous.idempotencyKey : crypto.randomUUID(),
    });
    this.reviewing.set(true);
  }

  private start(): void {
    this.problem.set('');
    this.sending.set(true);
  }

  private finish(): void {
    this.sending.set(false);
  }
}
