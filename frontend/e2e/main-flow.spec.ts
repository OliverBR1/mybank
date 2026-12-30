import { APIRequestContext, Browser, Page, expect, test } from '@playwright/test';

const MAILPIT = 'http://localhost:8025';
const PASSWORD = 'uma-boa-senha';

interface Person {
  name: string;
  email: string;
  document: string;
}

test('two people open accounts and one transfers to the other', async ({ browser, request }) => {
  const ana = person('Ana Souza');
  const bruno = person('Bruno Lima');
  const [anaPage, brunoPage] = await Promise.all([
    openAccount(browser, request, ana),
    openAccount(browser, request, bruno),
  ]);
  const brunoNumber = (await brunoPage.getByText(/^\s*Conta \d{8}-\d/).innerText()).match(
    /\d{8}-\d/,
  )![0];

  await anaPage.getByRole('link', { name: 'Transferir' }).first().click();
  await anaPage.getByLabel('Conta de destino').fill(brunoNumber);
  await anaPage.getByLabel('Valor').pressSequentially('15025');
  await anaPage.getByRole('button', { name: 'Continuar' }).click();
  await expect(anaPage.getByText('Bruno L.')).toBeVisible();
  await expect(anaPage.getByText('R$ 150,25')).toBeVisible();
  await anaPage.getByRole('button', { name: 'Confirmar transferência' }).click();
  await expect(anaPage.getByRole('heading', { name: 'Transferência feita' })).toBeVisible();

  await anaPage.getByRole('link', { name: 'Voltar ao início' }).click();
  await expect(anaPage.getByText('R$ 849,75')).toBeVisible();
  await anaPage.getByRole('link', { name: 'Ver extrato' }).click();
  const entries = anaPage.getByRole('listitem');
  await expect(entries).toHaveCount(2);
  await expect(entries.first()).toContainText('Transferência para Bruno L.');
  await expect(entries.first()).toContainText('− R$ 150,25');

  // What arrived meanwhile shows up when coming back to the page.
  await brunoPage.getByRole('link', { name: 'Ver extrato' }).click();
  await expect(brunoPage.getByRole('heading', { name: 'Extrato' })).toBeVisible();
  await brunoPage.getByRole('link', { name: 'Início' }).click();
  await expect(brunoPage.getByText('R$ 1.150,25')).toBeVisible();
  await expect(brunoPage.getByRole('listitem').first()).toContainText('Transferência de Ana S.');

  await Promise.all([
    findEmail(request, ana.email, 'Você transferiu'),
    findEmail(request, bruno.email, 'Você recebeu'),
  ]);

  await anaPage.getByRole('button', { name: 'Sair' }).click();
  await expect(anaPage.getByRole('link', { name: 'Abrir conta' })).toBeVisible();
  await anaPage.goto('/extrato');
  await expect(anaPage.getByText('Entre na sua conta para continuar.')).toBeVisible();
});

/** Registers, logs in, confirms the e-mail and waits for the account. Each person has their own cookies. */
async function openAccount(
  browser: Browser,
  request: APIRequestContext,
  { name, email, document }: Person,
): Promise<Page> {
  const page = await (await browser.newContext()).newPage();
  await page.goto('/');
  await page.getByRole('link', { name: 'Abrir conta' }).click();
  await page.getByLabel('Nome completo').fill(name);
  await page.getByLabel('E-mail').fill(email);
  await page.getByLabel('CPF fictício').fill(document);
  await page.getByLabel('Data de nascimento').fill('1990-05-20');
  await page.getByLabel('Senha', { exact: true }).fill(PASSWORD);
  await page.getByRole('button', { name: 'Abrir conta' }).click();
  await expect(page.getByRole('heading', { name: 'Cadastro feito' })).toBeVisible();

  await page.getByRole('link', { name: 'Entrar' }).click();
  await page.locator('#username').fill(email);
  await page.locator('#password').fill(PASSWORD);
  await page.locator('#kc-login').click();
  await expect(page).toHaveURL(/VERIFY_EMAIL/);

  const message = await findEmail(request, email, 'Verificar email');
  await page.goto(message.match(/http:\/\/localhost:8081\S+/)![0]);
  await expect(page).toHaveURL('/inicio');
  await expect(page.getByRole('heading', { name: `Olá, ${name.split(' ')[0]}` })).toBeVisible();
  await expect(page.getByText('R$ 1.000,00').first()).toBeVisible();
  return page;
}

/** Waits for a message whose subject contains the text and returns its body. */
async function findEmail(request: APIRequestContext, to: string, subject: string): Promise<string> {
  let id: string | undefined;
  await expect
    .poll(
      async () => {
        const query = encodeURIComponent(`to:"${to}" subject:"${subject}"`);
        const found = await request.get(`${MAILPIT}/api/v1/search?query=${query}`);
        id = (await found.json()).messages[0]?.ID;
        return id;
      },
      { message: `e-mail about "${subject}" to ${to}`, timeout: 40_000 },
    )
    .toBeTruthy();
  return (await (await request.get(`${MAILPIT}/api/v1/message/${id}`)).json()).Text;
}

function person(name: string): Person {
  const id = crypto.randomUUID().slice(0, 8);
  const first = name.split(' ')[0].toLowerCase();
  return { name, email: `${first}-${id}@mybank.test`, document: randomCpf() };
}

function randomCpf(): string {
  const digits = Array.from({ length: 9 }, () => Math.floor(Math.random() * 10));
  for (const length of [9, 10]) {
    const sum = digits.reduce((total, digit, i) => total + digit * (length + 1 - i), 0);
    const remainder = sum % 11;
    digits.push(remainder < 2 ? 0 : 11 - remainder);
  }
  return digits.join('');
}
