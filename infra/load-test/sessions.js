// Measures the calls of the home page (account and statement) through the gateway, each with a session.
// It creates one user, logs in several times, warms up for 20 s and measures for 30 s. See the README.
import http from 'k6/http';
import { check, fail, sleep } from 'k6';

const HOST = __ENV.HOST || 'host.docker.internal';
const RATE = Number(__ENV.RATE || 100);
const SESSIONS = 20;
const GATEWAY = 'http://localhost:8080';
const MAILPIT = 'http://localhost:8025';

const load = { executor: 'constant-arrival-rate', rate: RATE, preAllocatedVUs: 50, maxVUs: 200 };

export const options = {
  scenarios: {
    warmup: { ...load, duration: '20s', tags: { phase: 'warmup' } },
    measure: { ...load, duration: '30s', startTime: '20s', tags: { phase: 'measure' } },
  },
  thresholds: {
    'http_req_failed{phase:measure}': ['rate==0'],
    'http_req_duration{phase:measure,name:account}': ['p(95)<500'],
    'http_req_duration{phase:measure,name:statement}': ['p(95)<500'],
    'dropped_iterations{phase:measure}': ['count==0'],
  },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
};

/** Calls "localhost" from inside a container. The cookies are kept by hand because the Keycloak ones are Secure. */
function send(method, url, body, cookies, params = {}) {
  const host = url.split('/')[2];
  const response = http.request(method, url.replace('//localhost', `//${HOST}`), body, {
    redirects: 0,
    ...params,
    jar: new http.CookieJar(),
    cookies,
    headers: { Host: host, ...params.headers },
  });
  for (const [name, values] of Object.entries(response.cookies)) {
    cookies[name] = values[values.length - 1].value;
  }
  return response;
}

function follow(response, cookies) {
  let current = response;
  while (current.status >= 300 && current.status < 400) {
    const location = current.headers.Location;
    current = send('GET', location.startsWith('/') ? GATEWAY + location : location, null, cookies);
    if (location.endsWith('/inicio')) break;
  }
  return current;
}

function cpf() {
  const digits = Array.from({ length: 9 }, () => Math.floor(Math.random() * 10));
  for (const size of [9, 10]) {
    const sum = digits.slice(0, size).reduce((total, digit, i) => total + digit * (size + 1 - i), 0);
    digits.push(((sum * 10) % 11) % 10);
  }
  return digits.join('');
}

/** Keycloak only asks for it in the first login. The e-mail arrives in Mailpit. */
function confirmationLink(user) {
  for (let i = 0; i < 20; i++) {
    const found = send('GET', `${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:${user.email}`)}`, null, {});
    const [message] = found.json('messages');
    if (message) {
      const text = send('GET', `${MAILPIT}/api/v1/message/${message.ID}`, null, {}).json('Text');
      return text.match(/http:\/\/localhost:8081\/\S+/)[0];
    }
    sleep(0.5);
  }
  return fail('The confirmation e-mail did not arrive');
}

function login(user) {
  const cookies = {};
  const page = follow(send('GET', `${GATEWAY}/oauth2/authorization/keycloak`, null, cookies), cookies);
  const action = page.html('#kc-form-login').attr('action');
  if (!action) fail(`No login form: ${page.status}`);
  const landing = follow(
    send('POST', action, { username: user.email, password: user.password }, cookies), cookies);
  if (landing.url.includes('VERIFY_EMAIL')) {
    follow(send('GET', confirmationLink(user), null, cookies), cookies);
  }
  return cookies.MYBANK_SESSION;
}

export function setup() {
  const id = `${Date.now()}`;
  const user = {
    name: 'Carga Teste',
    email: `carga-${id}@mybank.test`,
    document: cpf(),
    birthDate: '1990-01-01',
    password: 'uma-boa-senha',
  };
  const cookies = {};
  send('GET', `${GATEWAY}/api/users/me`, null, cookies);
  const created = send('POST', `${GATEWAY}/api/users`, JSON.stringify(user), cookies, {
    headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': cookies['XSRF-TOKEN'] },
  });
  if (created.status !== 201) fail(`Registration: ${created.status} ${created.body}`);

  const sessions = Array.from({ length: SESSIONS }, () => login(user));
  for (let i = 0; i < 60; i++) {
    const account = send('GET', `${GATEWAY}/api/accounts/me`, null, { MYBANK_SESSION: sessions[0] });
    if (account.status === 200) return sessions;
    sleep(1);
  }
  return fail('The account was not opened. Are the services and the messaging running?');
}

export default function (sessions) {
  const cookies = { MYBANK_SESSION: sessions[__VU % sessions.length] };
  const account = send('GET', `${GATEWAY}/api/accounts/me`, null, cookies, { tags: { name: 'account' } });
  const statement = send('GET', `${GATEWAY}/api/accounts/me/statement?size=5`, null, cookies,
    { tags: { name: 'statement' } });
  check(account, { 'account 200': (r) => r.status === 200 });
  check(statement, { 'statement 200': (r) => r.status === 200 });
}
