import { Component, inject } from '@angular/core';
import { MatButton } from '@angular/material/button';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { LOGIN_URL } from '../../api/session';
import { Entry } from '../../api/accounts-api';
import { EntryList } from '../../shared/entry-list';
import { Notice } from '../../shared/notice';

/** Why someone was sent here. "login" comes from the gateway, in mybank.login-error-url. */
const REASONS: Record<string, string> = {
  sessao: 'Entre na sua conta para continuar.',
  login: 'Não foi possível entrar. Tente novamente.',
};

@Component({
  selector: 'app-landing',
  imports: [EntryList, MatButton, Notice, RouterLink],
  templateUrl: './landing.html',
  styleUrl: './landing.scss',
})
export class Landing {
  protected readonly loginUrl = LOGIN_URL;
  protected readonly reason =
    REASONS[inject(ActivatedRoute).snapshot.queryParamMap.get('aviso') ?? ''];

  protected readonly example: Entry[] = [
    {
      id: '3',
      type: 'CREDIT',
      reason: 'TRANSFER',
      amount: 85,
      counterpartName: 'Rafael M.',
      createdAt: '2026-12-12T21:40:00Z',
    },
    {
      id: '2',
      type: 'DEBIT',
      reason: 'TRANSFER',
      amount: 150.25,
      counterpartName: 'Maria S.',
      createdAt: '2026-12-10T14:05:00Z',
    },
    {
      id: '1',
      type: 'CREDIT',
      reason: 'INITIAL_BALANCE',
      amount: 1000,
      counterpartName: null,
      createdAt: '2026-12-10T13:58:00Z',
    },
  ];
}
