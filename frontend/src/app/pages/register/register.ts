import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButton, MatIconButton } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIcon } from '@angular/material/icon';
import { MatInput } from '@angular/material/input';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { problemOf } from '../../api/problem';
import { LOGIN_URL } from '../../api/session';
import { UsersApi } from '../../api/users-api';
import { FocusOnShow } from '../../shared/focus-on-show';
import { errorText, showServerErrors } from '../../shared/form-errors';
import { Notice } from '../../shared/notice';

@Component({
  selector: 'app-register',
  imports: [
    FocusOnShow,
    MatButton,
    MatFormFieldModule,
    MatIcon,
    MatIconButton,
    MatInput,
    Notice,
    ReactiveFormsModule,
    RouterLink,
  ],
  templateUrl: './register.html',
  styleUrl: './register.scss',
})
export class Register {
  private readonly users = inject(UsersApi);

  protected readonly loginUrl = LOGIN_URL;
  protected readonly errorText = errorText;
  protected readonly form = inject(FormBuilder).nonNullable.group({
    name: ['', Validators.required],
    email: ['', Validators.required],
    document: ['', Validators.required],
    birthDate: ['', Validators.required],
    password: ['', Validators.required],
  });
  protected readonly passwordVisible = signal(false);
  protected readonly sending = signal(false);
  protected readonly problem = signal('');
  /** Where the confirmation goes, once the registration is done. */
  protected readonly registeredEmail = signal('');

  protected register(): void {
    if (this.form.invalid || this.sending()) {
      return;
    }
    this.problem.set('');
    this.sending.set(true);
    const registration = this.form.getRawValue();
    this.users
      .register(registration)
      .pipe(finalize(() => this.sending.set(false)))
      .subscribe({
        next: () => this.registeredEmail.set(registration.email),
        error: (error: unknown) => {
          const problem = problemOf(error);
          showServerErrors(this.form, problem.errors);
          this.problem.set(problem.message);
        },
      });
  }
}
