# MyBank

Banco digital de estudo, com dinheiro fictício.

## Estrutura

| Pasta | Conteúdo |
|---|---|
| `gateway` | Entrada única do sistema: login, sessão e rotas para os serviços (Spring Cloud Gateway) |
| `services/users` | Serviço de cadastro e perfil (Java 21, Spring Boot) |
| `services/accounts` | Serviço de contas, transferências e extrato (Java 21, Spring Boot) |
| `lambdas/notifications` | Lambda que avisa por e-mail sobre transferências (Java 21, sem Spring) |
| `frontend` | Site: cadastro, saldo, transferências e extrato (Angular) |
| `contracts` | Exemplos dos eventos trocados entre os serviços, usados nos testes dos dois lados |
| `infra` | Ambiente local em Docker Compose e realm do Keycloak |
| `infra/terraform` | Tópicos, filas e Lambda da mensageria |
| `infra/smoke-test` | Teste do fluxo SNS → SQS → Lambda → DLQ no Floci |
| `infra/load-test` | Teste de carga da página inicial, com k6 |

## Requisitos

JDK 21 (com `JAVA_HOME` definido) e Docker. O Terraform e o build do site rodam em contêiner. O Node 24 só é
necessário para desenvolver o site.

## Build e testes

```
./mvnw verify
```

## Ambiente local

```
./mvnw package -DskipTests
docker compose -f infra/compose.yaml up -d --build --wait
docker compose -f infra/compose.yaml down
```

Depois, inicie `users`, `accounts` e o gateway, cada um em um terminal, com os comandos das seções abaixo. O MyBank abre
em **http://localhost:8080**.

| Serviço | Endereço |
|---|---|
| PostgreSQL (bancos `users`, `accounts` e `keycloak`) | `localhost:5432` |
| Keycloak | http://localhost:8081 |
| Redis (sessões do gateway) | `localhost:6379` |
| Mailpit | http://localhost:8025 (SMTP em `localhost:1025`) |
| Floci (AWS) | http://localhost:4566 |
| Arquivos do site (abra pelo gateway) | http://localhost:4200 |

As senhas padrão estão em `infra/compose.yaml` e servem só para desenvolvimento. Para trocá-las,
defina as variáveis em `infra/.env` antes da primeira subida: os bancos só são criados uma vez.
O primeiro comando gera o JAR da Lambda. O Terraform cria os tópicos, as filas e a Lambda no Floci depois que o
ambiente sobe, o que leva cerca de um minuto (mais na primeira vez, por causa do download). O Floci guarda tudo em
memória: se ele reiniciar, rode o `up` de novo. Os serviços podem ser iniciados antes disso, porque tentam de novo até
a mensageria responder.

## Gateway

É a única entrada para o site e os serviços, em http://localhost:8080. Com o ambiente local e os serviços no ar:

```
./mvnw -pl gateway spring-boot:run
```

| Rota | Acesso | Resultado |
|---|---|---|
| `GET /oauth2/authorization/keycloak` | Público | Abre a tela de login do Keycloak |
| `POST /logout` | Com CSRF | Encerra a sessão no gateway e no Keycloak (204) |
| `POST /api/users` | Público, com CSRF | Encaminha para `POST /users` |
| `/api/users/**` | Com sessão | Encaminha para o serviço `users` |
| `/api/accounts/**` | Com sessão | Encaminha para o serviço `accounts` |
| `GET /actuator/health` | Público | Informa se o gateway está no ar |
| `GET` em qualquer outro endereço | Público | Entrega o site, que vem de `SITE_URL` |

- **Sessão:** o login fica no cookie `MYBANK_SESSION`, que o JavaScript não lê. Os tokens do Keycloak ficam
  no gateway, que os renova e envia aos serviços. A sessão acaba após 15 minutos sem uso.
- **CSRF:** todo `POST`, `PUT`, `PATCH` ou `DELETE` precisa repetir o valor do cookie `XSRF-TOKEN` no cabeçalho
  `X-XSRF-TOKEN`. O cookie chega na primeira resposta do gateway.
- **Sem login:** a API responde 401, sem redirecionar.
- **Depois do login:** o navegador vai para `HOME_URL` (`/inicio`) ou, se o login falhar, para `LOGIN_ERROR_URL`.
- **Mesmo endereço:** o site e a API saem do gateway, então o cookie funciona sem liberar a API para outros sites (CORS).

### Sessões no Redis

As sessões ficam no Redis (`REDIS_HOST`, `REDIS_PORT` e `REDIS_PASSWORD`), acessado com o Jedis. Por isso, reiniciar o
gateway não encerra o login de ninguém, e várias instâncias podem atender a mesma pessoa.

- **Só sessões:** saldo, transferências e extrato vêm sempre do PostgreSQL.
- **Redis fora do ar:** a API responde 503 em até cerca de 1 segundo, e o login volta para `LOGIN_ERROR_URL`. As páginas
  públicas continuam no ar. `/actuator/health` acusa o problema, mas `/actuator/health/readiness` não.
- **Redis reiniciado:** todos precisam entrar de novo. Nada é gravado em disco.
- **Memória cheia (128 MB no ambiente local):** o Redis recusa gravações em vez de apagar sessões. Até liberar espaço,
  logins novos falham e a API responde 503 também para quem já entrou, porque cada chamada renova o prazo da sessão.
- **Sessão ilegível**, como uma gravada por outra versão do Spring: conta como expirada.
- **Segurança:** a sessão contém os tokens do usuário e o segredo do cliente `gateway` no Keycloak. Fora do ambiente
  local, use TLS, rede privada e uma senha forte. Se trocar esse segredo, apague as sessões.


## Serviço `users`

Com o ambiente local no ar, o serviço responde em http://localhost:8082. Para o navegador, ele fica atrás do gateway:

```
./mvnw -pl services/users spring-boot:run
```

| Rota | Acesso | Resultado |
|---|---|---|
| `POST /users` | Público | Cadastra o usuário (`name`, `email`, `document`, `birthDate` e `password`) |
| `GET /users/me` | Token do Keycloak | Mostra o perfil de quem está logado |
| `GET /actuator/health` | Público | Informa se o serviço está no ar |

A senha vai direto para o Keycloak e não é gravada no nosso banco. O primeiro login envia um e-mail de
verificação, que chega no Mailpit.

Cada cadastro grava, na mesma transação, o evento `UserRegistered` na tabela `outbox`. Um processo do próprio serviço
envia os eventos ao SNS e só os apaga depois do envio, então nenhum se perde se a mensageria estiver fora do ar.

Os serviços seguem a arquitetura hexagonal, verificada por `ArchitectureTests`:

| Pacote | Conteúdo |
|---|---|
| `domain` | Regras de negócio em Java puro |
| `application` | Casos de uso e portas |
| `adapters` | Web, PostgreSQL, Keycloak e mensageria |
| `config` | Montagem dos casos de uso e segurança |

O realm em `infra/keycloak/mybank-realm.json` só é importado quando ainda não existe. Para aplicar mudanças
nesse arquivo, apague o ambiente com `docker compose -f infra/compose.yaml down -v`, o que também apaga os
bancos locais e os e-mails do Mailpit.

## Serviço `accounts`

Com o ambiente local no ar, o serviço responde em http://localhost:8083:

```
./mvnw -pl services/accounts spring-boot:run
```

| Rota | Acesso | Resultado |
|---|---|---|
| `GET /accounts/me` | Token do Keycloak | Mostra número, titular e saldo da conta de quem está logado |
| `GET /accounts/me/statement` | Token do Keycloak | Mostra o extrato, em páginas e por período |
| `GET /accounts/recipients/{number}` | Token do Keycloak | Mostra quem é o titular de uma conta, para confirmar o destino |
| `POST /accounts/me/transfers` | Token do Keycloak | Transfere para outra conta |
| `GET /actuator/health` | Público | Informa se o serviço está no ar |

A conta é aberta quando o evento `UserRegistered` chega: `users` → SNS → SQS → `accounts`. Isso leva cerca de um
segundo, e até lá a rota responde 404. A conta começa com R$ 1.000,00, registrados como um lançamento de crédito.
Um evento repetido não abre outra conta. Depois de cinco falhas, a mensagem vai para a fila
`accounts-user-registered-dlq`.

Lançamentos e transferências nunca mudam: o banco recusa alterações e exclusões.

### Transferências

```
POST /accounts/me/transfers
Idempotency-Key: 3f0c2a51-6f0e-4a43-9d1b-0d7c5b8e2a10

{"destinationNumber": "12345674-1", "amount": 150.25}
```

- **Confirmação:** antes de enviar, `GET /accounts/recipients/{number}` mostra quem vai receber, com o nome
  parcialmente mascarado ("Maria S.").
- **Clique duplo:** quem chama gera um UUID por transferência e o envia em `Idempotency-Key`. Repetir o pedido com a
  mesma chave devolve o primeiro comprovante, sem mover dinheiro de novo. Usar a chave com outro destino ou valor
  resulta em 422. Um pedido recusado não gasta a chave.
- **Valores:** a partir de R$ 0,01 e até o saldo. Saldo insuficiente ou transferência para a própria conta
  resultam em 422.
- **Consistência:** os dois saldos, os dois lançamentos e o evento são gravados na mesma transação, com as duas contas
  bloqueadas sempre na mesma ordem.
- **Evento:** cada transferência publica `TransferCompleted` no SNS, pela tabela `outbox`, como em `users`. Quem o
  recebe é a Lambda `notifications`.

### Extrato

`GET /accounts/me/statement?from=2026-12-01&to=2026-12-31&page=0&size=20` devolve os lançamentos do mais novo para o
mais antigo. Todos os parâmetros são opcionais. Os dois dias entram no período, no horário de Brasília, e cada página
tem até 100 lançamentos.

## Lambda `notifications`

Avisa por e-mail quem enviou e quem recebeu cada transferência: `accounts` → SNS → SQS → Lambda → e-mail. No ambiente
local, os e-mails caem no Mailpit, em http://localhost:8025. Cada pessoa vê o nome da outra só em parte ("Maria S.").

O Terraform instala a Lambda a partir do JAR. Depois de mudar o código, gere o JAR e atualize a mensageria:

```
./mvnw -pl lambdas/notifications package
docker compose -f infra/compose.yaml up -d messaging
```

Sem o JAR, o resto do ambiente sobe normalmente, e os eventos esperam na fila até a Lambda ser instalada.

- **Repetições:** a tabela `notifications-sent`, no DynamoDB, guarda por 30 dias o que já foi enviado, e um evento
  repetido não gera outro e-mail. Se a Lambda parar entre enviar e registrar, a pessoa pode receber o aviso duas vezes,
  o que é melhor do que não receber nenhum.
- **Falhas:** só as mensagens que falharam voltam para a fila, a cada 3 minutos. Depois de cinco falhas, elas vão para
  a fila `notifications-transfer-completed-dlq`. Se só uma das pessoas foi avisada, a nova tentativa avisa só a outra.
- **Logs:** ficam no grupo `/aws/lambda/notifications`, em JSON, com o mesmo ID de correlação do pedido e sem nomes
  nem e-mails.

Para conferir o caminho completo com o ambiente no ar, use o Git Bash ou outro terminal Unix:

```
sh infra/verify-notifications.sh
```

## Site

Feito em Angular com Angular Material, em `frontend`. O Compose o constrói e o serve com nginx. Depois de mudar o código:

```
docker compose -f infra/compose.yaml up -d --build frontend
```

| Página | Conteúdo |
|---|---|
| `/` | Apresentação, com entrada e cadastro |
| `/cadastro` | Cadastro. O login usa a tela do Keycloak |
| `/inicio` | Saldo, número da conta e últimas movimentações |
| `/transferir` | Transferência, com confirmação de quem recebe |
| `/extrato` | Extrato em páginas, com filtro por período |

- **Conta nova:** enquanto a conta não existe, as páginas mostram "Estamos criando sua conta" e tentam de novo sozinhas.
- **Resposta perdida:** se a conexão cair durante uma transferência, repetir o envio usa a mesma `Idempotency-Key`, e o
  dinheiro sai uma vez só.
- **Validação:** as regras ficam nos serviços. O site mostra a mensagem de cada campo que eles devolvem.
- **Segurança:** uma Content-Security-Policy só permite scripts do próprio site.

Para desenvolver com atualização automática, troque o contêiner pelo servidor do Angular e continue usando
http://localhost:8080:

```
docker compose -f infra/compose.yaml stop frontend
cd frontend
npm ci
npm start
```

| Comando, em `frontend` | Resultado |
|---|---|
| `npm test` | Testes unitários |
| `npm run e2e` | Teste ponta a ponta em um navegador, com todo o ambiente no ar |
| `npm run format` | Formata o código |

O teste ponta a ponta cadastra duas pessoas fictícias no ambiente local e precisa do navegador, instalado uma vez com
`npx playwright install chromium`.

## Teste de mensageria

Usa um Floci próprio e descartável, sem afetar o ambiente local.

```
./mvnw -pl infra/smoke-test/lambda package
docker compose -f infra/smoke-test/compose.yaml run --rm verify
docker compose -f infra/smoke-test/compose.yaml down
```

## Teste de carga

Mede as chamadas da página inicial (conta e extrato) pelo gateway. Com o ambiente local, os serviços e o gateway no ar:

```
docker run --rm -v "${PWD}/infra/load-test:/t:ro" grafana/k6:2.4.0 run /t/sessions.js
```

O teste cria um usuário no ambiente local e leva cerca de um minuto. No Linux, acrescente `--network host` antes da
imagem e `-e HOST=localhost` depois de `run`. Ele não roda no CI, onde os tempos variam demais.

### Sessão em memória ou no Redis

Medido em 30/12/2026, com 100 visitas por segundo, 20 sessões e três rodadas alternadas de cada versão, tudo na mesma
máquina com Windows e Docker Desktop. A tabela mostra o resultado do meio das três rodadas e, entre parênteses, o menor
e o maior.

| Chamada | Mediana em memória | Mediana no Redis | p95 em memória | p95 no Redis |
|---|---|---|---|---|
| Conta | 8 ms (7 a 10) | 16 ms (16 a 19) | 59 ms (24 a 78) | 44 ms (43 a 73) |
| Extrato | 13 ms (11 a 15) | 23 ms (23 a 26) | 75 ms (34 a 103) | 60 ms (56 a 99) |

O Redis não deixa o sistema mais rápido: cada chamada ficou de 8 a 10 ms mais lenta na mediana. São 6 comandos por
chamada, e cada ida e volta ao contêiner leva cerca de 1,2 ms neste ambiente. O p95 variou demais entre as rodadas para
comparar. O ganho é manter o login quando o gateway reinicia e poder usar várias instâncias.
