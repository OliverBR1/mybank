import { Component, inject, signal } from '@angular/core';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { MatProgressBar } from '@angular/material/progress-bar';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { problemOf } from '../api/problem';
import { Session } from '../api/session';
import { Notice } from '../shared/notice';
import { CurrentAccount } from './current-account';

@Component({
  selector: 'app-shell',
  imports: [MatButton, MatIcon, MatProgressBar, Notice, RouterLink, RouterLinkActive, RouterOutlet],
  providers: [CurrentAccount],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
})
export class Shell {
  protected readonly current = inject(CurrentAccount);
  private readonly session = inject(Session);
  private readonly snackBar = inject(MatSnackBar);
  protected readonly leaving = signal(false);

  protected readonly links = [
    { path: '/inicio', icon: 'home', label: 'Início' },
    { path: '/transferir', icon: 'swap_horiz', label: 'Transferir' },
    { path: '/extrato', icon: 'receipt_long', label: 'Extrato' },
  ];

  protected logout(): void {
    this.leaving.set(true);
    this.session.logout().subscribe({
      error: (error: unknown) => {
        this.leaving.set(false);
        this.snackBar.open(problemOf(error).message, 'Fechar');
      },
    });
  }
}
