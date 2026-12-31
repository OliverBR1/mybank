# Tutorial: rodar e testar o MyBank na sua máquina

Este guia vai do projeto recém-baixado até uma transferência entre duas contas. Os comandos são para o PowerShell do
Windows e devem ser executados na raiz do projeto. No Linux ou no macOS, troque `.\mvnw.cmd` por `sh ./mvnw`.

Para entender como cada parte funciona, veja o [README](README.md).

## 1. Prepare a máquina

| Ferramenta | Para quê |
|---|---|
| Docker Desktop, aberto | Banco, Keycloak, Redis, e-mail, AWS simulada e site |
| JDK 21, com `JAVA_HOME` definido | Compilar e rodar os serviços |
| Node 24 (opcional) | Testes do site |
| Git Bash (opcional) | Script que confere os e-mails |

O Maven não precisa ser instalado: o `mvnw` o baixa.

Confira o Java:

```powershell
.\mvnw.cmd --version
```

A saída deve mostrar `Java version: 21`. Se aparecer um erro sobre `JAVA_HOME`, defina a variável com a pasta do seu
JDK. Os JDKs baixados pelo IntelliJ ficam em `.jdks`, na sua pasta de usuário. Por exemplo:

```powershell
[Environment]::SetEnvironmentVariable('JAVA_HOME', "$env:USERPROFILE\.jdks\openjdk-21.0.2", 'User')
```

Depois, feche e abra o terminal (e o IntelliJ, se usar o terminal dele).

As portas 1025, 4200, 4566, 5432, 6379, 8025 e 8080 a 8083 precisam estar livres.

## 2. Compile o projeto

```powershell
.\mvnw.cmd package -DskipTests
```

Faça isso **antes** de subir o Docker. Este passo gera o JAR da Lambda, e sem ele as transferências funcionam, mas os
e-mails de aviso não chegam.

## 3. Suba o ambiente

```powershell
docker compose -f infra/compose.yaml up -d --build --wait
```

A primeira vez demora mais, por causa dos downloads. Em seguida, espere a criação das filas e da Lambda:

```powershell
docker wait mybank-messaging-1
```

O resultado esperado é `0`.

## 4. Inicie os serviços

Abra **três terminais** na raiz do projeto e deixe um comando rodando em cada um.

Terminal 1, cadastro:

```powershell
.\mvnw.cmd -pl services/users spring-boot:run
```

Terminal 2, contas:

```powershell
.\mvnw.cmd -pl services/accounts spring-boot:run
```

Terminal 3, gateway:

```powershell
.\mvnw.cmd -pl gateway spring-boot:run
```

Em um quarto terminal, confira se os três responderam:

```powershell
8080, 8082, 8083 | ForEach-Object { "$_ " + (Invoke-RestMethod "http://localhost:$_/actuator/health/readiness").status }
```

Cada porta deve mostrar `UP`. Se der erro de conexão, espere alguns segundos e repita.

## 5. Teste pelo navegador

Use **http://localhost:8080** ou **http://127.0.0.1:8080**, sem trocar de um para o outro: cada endereço tem o próprio
login. A porta 4200 só tem os arquivos do site, e o login não funciona por ela.

### Abra a primeira conta

1. Em http://localhost:8080, clique em **Abrir conta** e preencha:

   | Campo | Exemplo |
   |---|---|
   | Nome completo | Ana Souza |
   | E-mail | `ana@mybank.test` |
   | CPF fictício | `529.982.247-25` |
   | Data de nascimento | 20/05/1990 |
   | Senha | Qualquer uma com 8 caracteres ou mais, que você não use em outro lugar |

2. Clique em **Entrar** e faça login com o e-mail e a senha.
3. O Keycloak pede a confirmação do e-mail. Abra o Mailpit, em http://localhost:8025, que recebe todos os e-mails do
   ambiente, e clique no link da mensagem. Nenhum e-mail sai da sua máquina.
4. A página inicial mostra o saldo de **R$ 1.000,00**. Se aparecer "Estamos criando sua conta", espere: ela se atualiza
   sozinha.

### Abra a segunda conta

Repita os passos em uma **janela anônima**, para manter os dois logins abertos. Use, por exemplo, Bruno Lima,
`bruno@mybank.test` e o CPF `111.444.777-35`. Copie o link de confirmação do Mailpit e cole-o na janela anônima.

Anote o número da conta, que aparece na página inicial no formato `12345678-9`.

### Faça uma transferência

1. Na janela da Ana, clique em **Transferir**, informe a conta do Bruno e o valor de R$ 150,25 e clique em **Continuar**.
2. Confira se o destinatário aparece como "Bruno L." e clique em **Confirmar transferência**.
3. Verifique o resultado:

   | Onde | Resultado esperado |
   |---|---|
   | Página inicial da Ana | R$ 849,75 |
   | Página inicial do Bruno, depois de recarregar | R$ 1.150,25 |
   | Extrato da Ana | "Transferência para Bruno L.", além do crédito inicial |
   | Mailpit | Um e-mail "Você transferiu" e outro "Você recebeu" |

Experimente também o que deve ser recusado: um valor maior que o saldo e uma transferência para a própria conta.

## 6. Rode os testes automatizados

| Teste | Precisa de |
|---|---|
| Serviços, gateway e Lambda | Docker aberto |
| Site | Node 24 |
| E-mails da Lambda | Ambiente no ar (passo 3) e Git Bash |
| Ponta a ponta | Tudo no ar (passos 3 e 4) e Node 24 |

**Serviços, gateway e Lambda.** Os testes criam contêineres próprios e não mexem nos seus dados. Pare os serviços do
passo 4 antes, porque este comando recompila o projeto. O `-T 3` testa até três módulos ao mesmo tempo; retire-o se a
máquina ficar lenta.

```powershell
.\mvnw.cmd -T 3 verify
```

**Site.** Instale as dependências na primeira vez:

```powershell
npm --prefix frontend ci
```

```powershell
npm --prefix frontend test
```

**E-mails da Lambda.** O script anuncia uma transferência fictícia e confere se cada pessoa recebe um só e-mail:

```powershell
& "C:\Program Files\Git\bin\sh.exe" infra/verify-notifications.sh
```

**Ponta a ponta.** Repete o passo 5 em um navegador automático e deixa duas pessoas fictícias no banco local. Na
primeira vez, instale o navegador do Playwright:

```powershell
cd frontend
npx playwright install chromium
```

Depois, ainda em `frontend`:

```powershell
npm run e2e
```

## 7. Pare e recomece

Encerre os três serviços com `Ctrl+C`. Depois, escolha:

| Comando | Efeito |
|---|---|
| `docker compose -f infra/compose.yaml down` | Desliga o ambiente e **mantém** usuários, contas e e-mails do Mailpit |
| `docker compose -f infra/compose.yaml down -v` | Desliga e **apaga tudo**, para começar do zero |

Nos dois casos, os logins abertos se perdem.

Para voltar a usar, repita os passos 3 e 4. Faça isso também depois de reiniciar o computador ou o Docker, mesmo que os
contêineres pareçam no ar: a AWS simulada guarda as filas só em memória.

Se mudar o código:

| Parte | O que fazer |
|---|---|
| `users`, `accounts` ou `gateway` | Reinicie o serviço no terminal dele |
| Lambda | Repita os passos 2 e 3 |
| Site | Repita o passo 3 |

## Problemas comuns

| Sintoma | Causa provável e solução |
|---|---|
| Erro sobre `JAVA_HOME` no `mvnw` | A variável não está definida. Veja o passo 1 e abra um terminal novo |
| `docker` não consegue se conectar | O Docker Desktop está fechado ou ainda iniciando |
| "Port already in use" ou "port is already allocated" | Outro programa usa a porta. Descubra qual com `Get-Process -Id (Get-NetTCPConnection -LocalPort 8080 -State Listen).OwningProcess` |
| Erro `405 (Not Allowed)` em `/api/users` ao cadastrar | O site foi aberto pela porta 4200, que só entrega os arquivos. Abra http://localhost:8080 ou http://127.0.0.1:8080 |
| O site abre, mas o cadastro falha | O serviço `users` não está no ar. Repita a conferência do passo 4 |
| "Estamos criando sua conta" não some | O `accounts` está parado ou as filas não existem. Confira o passo 4 e repita o passo 3 |
| A transferência funciona, mas o e-mail não chega | A Lambda não foi instalada. Repita os passos 2 e 3. Os avisos pendentes ainda chegam, se a AWS simulada não tiver reiniciado |
| CPF ou e-mail já cadastrado | Use outro (há geradores de CPF fictício na internet) ou apague tudo com `down -v` |
| O e-mail de confirmação não chega na sua caixa (Outlook, Gmail...) | Nenhum e-mail sai da máquina, mesmo que o endereço seja real. Abra o Mailpit, em http://localhost:8025, e use a mensagem mais recente |
| O login caiu sozinho | A sessão termina após 15 minutos sem uso, ou quando o Redis reinicia |

Para ver os logs de um contêiner, troque o nome no final (`keycloak`, `floci`, `messaging`, `postgres`...):

```powershell
docker compose -f infra/compose.yaml logs --tail 50 messaging
```
