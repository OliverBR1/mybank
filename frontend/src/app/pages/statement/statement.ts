import { httpResource } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButton } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { MatPaginator, MatPaginatorIntl } from '@angular/material/paginator';
import { MatProgressBar } from '@angular/material/progress-bar';
import { STATEMENT_URL, StatementPage } from '../../api/accounts-api';
import { problemOf } from '../../api/problem';
import { EntryList } from '../../shared/entry-list';
import { keepLast } from '../../shared/keep-last';
import { Notice } from '../../shared/notice';
import { PortuguesePaginator } from './portuguese-paginator';

const PAGE_SIZE = 20;

@Component({
  selector: 'app-statement',
  imports: [
    EntryList,
    MatButton,
    MatFormFieldModule,
    MatInput,
    MatPaginator,
    MatProgressBar,
    Notice,
    ReactiveFormsModule,
  ],
  providers: [{ provide: MatPaginatorIntl, useClass: PortuguesePaginator }],
  templateUrl: './statement.html',
  styleUrl: './statement.scss',
})
export class Statement {
  /** ISO dates, or empty for a period open on that side. */
  protected readonly form = inject(FormBuilder).nonNullable.group({ from: '', to: '' });
  private readonly query = signal({ from: '', to: '', page: 0 });

  protected readonly resource = httpResource<StatementPage>(() => {
    const { from, to, page } = this.query();
    return {
      url: STATEMENT_URL,
      params: { ...(from && { from }), ...(to && { to }), page, size: PAGE_SIZE },
    };
  });
  protected readonly statement = keepLast(() =>
    this.resource.hasValue() ? this.resource.value() : undefined,
  );
  protected readonly filtered = computed(() => !!this.query().from || !!this.query().to);
  protected readonly problem = computed(() => {
    const error = this.resource.error();
    if (!error) {
      return undefined;
    }
    const { message, errors, refused } = problemOf(error);
    return { message: errors['from'] ?? message, refused };
  });

  protected filter(): void {
    this.query.set({ ...this.form.getRawValue(), page: 0 });
  }

  protected clear(): void {
    this.form.reset();
    this.filter();
  }

  protected goTo(page: number): void {
    this.query.update((query) => ({ ...query, page }));
  }
}
