# MyBank

Banco digital de estudo, com dinheiro fictício.

## Estrutura

| Pasta | Conteúdo |
|---|---|
| `gateway` | Entrada única do sistema: login, sessão e rotas para os serviços (Spring Cloud Gateway) |
| `services/users` | Serviço de cadastro e perfil (Java 21, Spring Boot) |
| `infra` | Ambiente local em Docker Compose e realm do Keycloak |
| `infra/smoke-test` | Teste do fluxo SNS → SQS → Lambda → DLQ no Floci |

## Requisitos

JDK 21 (com `JAVA_HOME` definido) e Docker. O Terraform roda em contêiner.

## Build e testes

```
./mvnw verify
```

## Ambiente local

```
docker compose -f infra/compose.yaml up -d --wait
docker compose -f infra/compose.yaml down
```

| Serviço | Endereço |
|---|---|
| PostgreSQL (bancos `users`, `accounts` e `keycloak`) | `localhost:5432` |
| Keycloak | http://localhost:8081 |
| Mailpit | http://localhost:8025 (SMTP em `localhost:1025`) |
| Floci (AWS) | http://localhost:4566 |

As senhas padrão estão em `infra/compose.yaml` e servem só para desenvolvimento. Para trocá-las,
defina as variáveis em `infra/.env` antes da primeira subida: os bancos só são criados uma vez.
O Floci guarda tudo em memória, então filas e tópicos somem quando ele reinicia.

## Gateway

É a única entrada para os serviços, em http://localhost:8080. Com o ambiente local e o serviço `users` no ar:

```
./mvnw -pl gateway spring-boot:run
```

| Rota | Acesso | Resultado |
|---|---|---|
| `GET /oauth2/authorization/keycloak` | Público | Abre a tela de login do Keycloak |
| `POST /logout` | Com CSRF | Encerra a sessão no gateway e no Keycloak (204) |
| `POST /api/users` | Público, com CSRF | Encaminha para `POST /users` |
| `/api/users/**` | Com sessão | Encaminha para o serviço `users` |
| `GET /actuator/health` | Público | Informa se o gateway está no ar |

- **Sessão:** o login fica no cookie `MYBANK_SESSION`, que o JavaScript não lê. Os tokens do Keycloak ficam
  no gateway, que os renova e envia aos serviços. A sessão acaba após 15 minutos sem uso.
- **CSRF:** todo `POST`, `PUT`, `PATCH` ou `DELETE` precisa repetir o valor do cookie `XSRF-TOKEN` no cabeçalho
  `X-XSRF-TOKEN`. O cookie chega na primeira resposta do gateway.
- **Sem login:** a API responde 401, sem redirecionar.
- **Depois do login:** o navegador vai para `HOME_URL`, por enquanto `/api/users/me`.

As sessões ficam na memória: reiniciar o gateway encerra todas, e mais de uma instância exigiria um armazenamento
compartilhado.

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

O código segue a arquitetura hexagonal, verificada por `ArchitectureTests`:

| Pacote | Conteúdo |
|---|---|
| `domain` | Regras de negócio em Java puro |
| `application` | Casos de uso e portas |
| `adapters` | Web, PostgreSQL e Keycloak |
| `config` | Montagem dos casos de uso e segurança |

O realm em `infra/keycloak/mybank-realm.json` só é importado quando ainda não existe. Para aplicar mudanças
nesse arquivo, apague o ambiente com `docker compose -f infra/compose.yaml down -v`, o que também apaga os
bancos locais.

## Teste de mensageria

Usa um Floci próprio e descartável, sem afetar o ambiente local.

```
./mvnw -pl infra/smoke-test/lambda package
docker compose -f infra/smoke-test/compose.yaml run --rm verify
docker compose -f infra/smoke-test/compose.yaml down
```
