import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, input } from '@angular/core';
import { MatIcon } from '@angular/material/icon';
import { Entry } from '../api/accounts-api';

@Component({
  selector: 'app-entry-list',
  imports: [CurrencyPipe, DatePipe, MatIcon],
  template: `
    <ul>
      @for (entry of entries(); track entry.id) {
        <li>
          <mat-icon [svgIcon]="entry.type === 'CREDIT' ? 'arrow_downward' : 'arrow_upward'" />
          <div class="what">
            <span>{{ describe(entry) }}</span>
            <time class="muted" [attr.datetime]="entry.createdAt">
              {{ entry.createdAt | date: "d 'de' MMM 'de' y, HH:mm" }}
            </time>
          </div>
          <span class="amount" [class.credit]="entry.type === 'CREDIT'">
            {{ entry.type === 'CREDIT' ? '+' : '−' }} {{ entry.amount | currency }}
          </span>
        </li>
      }
    </ul>
  `,
  styles: `
    ul {
      list-style: none;
      margin: 0;
      padding: 0;
    }

    li {
      display: flex;
      align-items: center;
      gap: 0.875rem;
      padding: 0.875rem 0;
    }

    li + li {
      border-top: 1px solid var(--mat-sys-outline-variant);
    }

    mat-icon {
      flex: none;
      box-sizing: content-box;
      padding: 0.5rem;
      border-radius: 50%;
      background: var(--mat-sys-surface-container-high);
      color: var(--mat-sys-on-surface-variant);
    }

    .what {
      flex: 1;
      min-width: 0;
      display: flex;
      flex-direction: column;
      overflow-wrap: anywhere;
    }

    time {
      font: var(--mat-sys-body-small);
    }

    .amount {
      font-weight: 600;
    }

    .credit {
      color: var(--app-credit);
    }
  `,
})
export class EntryList {
  readonly entries = input.required<Entry[]>();

  protected describe(entry: Entry): string {
    if (entry.reason === 'INITIAL_BALANCE') {
      return 'Saldo inicial';
    }
    return entry.type === 'CREDIT'
      ? `Transferência de ${entry.counterpartName}`
      : `Transferência para ${entry.counterpartName}`;
  }
}
