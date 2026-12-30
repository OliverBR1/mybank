import { DOCUMENT } from '@angular/common';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { Session, sessionInterceptor } from './session';

describe('session', () => {
  const assign = vi.fn();
  const http = () => TestBed.inject(HttpTestingController);

  beforeEach(() => {
    assign.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([sessionInterceptor])),
        provideHttpClientTesting(),
      ],
    });
  });

  it('sends the person to the public page when there is no session', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const failed = vi.fn();
    TestBed.inject(HttpClient).get('/api/accounts/me').subscribe({ error: failed });

    http().expectOne('/api/accounts/me').flush(null, { status: 401, statusText: 'Unauthorized' });

    expect(navigate).toHaveBeenCalledWith(['/'], { queryParams: { aviso: 'sessao' } });
    expect(failed).toHaveBeenCalled();
  });

  it('stays on the page after any other error', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    TestBed.inject(HttpClient)
      .get('/api/accounts/me')
      .subscribe({ error: () => {} });

    http().expectOne('/api/accounts/me').flush(null, { status: 503, statusText: 'Unavailable' });

    expect(navigate).not.toHaveBeenCalled();
  });

  it('reloads the site after the logout', () => {
    TestBed.overrideProvider(DOCUMENT, { useValue: { location: { assign } } });
    TestBed.inject(Session).logout().subscribe();
    expect(assign).not.toHaveBeenCalled();

    http()
      .expectOne({ method: 'POST', url: '/logout' })
      .flush(null, { status: 204, statusText: '' });

    expect(assign).toHaveBeenCalledWith('/');
  });
});
