import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface Registration {
  name: string;
  email: string;
  document: string;
  /** ISO date, such as 1990-12-31. */
  birthDate: string;
  password: string;
}

@Injectable({ providedIn: 'root' })
export class UsersApi {
  private readonly http = inject(HttpClient);

  register(registration: Registration): Observable<unknown> {
    return this.http.post('/api/users', registration);
  }
}
