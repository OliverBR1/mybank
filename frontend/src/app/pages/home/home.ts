import { CdkCopyToClipboard } from '@angular/cdk/clipboard';
import { CurrencyPipe } from '@angular/common';
import { httpResource } from '@angular/common/http';
import { Component, computed, inject } from '@angular/core';
import { MatButton, MatIconButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { MatProgressBar } from '@angular/material/progress-bar';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import { STATEMENT_URL, StatementPage } from '../../api/accounts-api';
import { problemOf } from '../../api/problem';
import { EntryList } from '../../shared/entry-list';
import { Notice } from '../../shared/notice';
import { CurrentAccount } from '../../shell/current-account';

const LATEST = 5;

@Component({
  selector: 'app-home',
  imports: [
    CdkCopyToClipboard,
    CurrencyPipe,
    EntryList,
    MatButton,
    MatIcon,
    MatIconButton,
    MatProgressBar,
    Notice,
    RouterLink,
  ],
  templateUrl: './home.html',
  styleUrl: './home.scss',
})
export class Home {
  private readonly current = inject(CurrentAccount);
  private readonly snackBar = inject(MatSnackBar);

  protected readonly account = this.current.account;
  protected readonly firstName = computed(() => this.account()?.holderName.split(' ')[0]);
  protected readonly latest = httpResource<StatementPage>(() => ({
    url: STATEMENT_URL,
    params: { size: LATEST },
  }));
  protected readonly problem = computed(() => {
    const error = this.latest.error();
    return error && problemOf(error);
  });

  constructor() {
    // Someone may have sent money since the last visit to this page.
    this.current.reload();
  }

  protected copied(success: boolean): void {
    const message = success ? 'Número da conta copiado.' : 'Não foi possível copiar o número.';
    this.snackBar.open(message, undefined, { duration: 3000 });
  }
}
