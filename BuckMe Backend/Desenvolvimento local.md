---
tags: [buckme, backend]
---
# Desenvolvimento local

[[Início]] · [[API REST]] · [[Deploy]]

O `pom.xml` declara Java 17, Spring Boot 4.2.0, Spring MVC, Spring Security, JPA, Flyway e JJWT 0.12.6. Use o Maven Wrapper incluído. O ambiente local e o Compose usam PostgreSQL 16. H2 em memória com modo PostgreSQL fica restrito ao perfil de testes.

## Execução

Para desenvolvimento com hot reload, suba só o banco na raiz do projeto BuckMe, um nível acima deste repositório, com `docker compose up -d --wait postgres`. Se a stack completa estiver em execução, pare os serviços de aplicação com `docker compose stop backend frontend`. O proxy Angular aponta para a porta 8089.

```bash
cd backend
PORT=8089 ./mvnw spring-boot:run
curl -fsS http://localhost:8089/api/health
```

Sem `PORT`, o backend usa 8080. Da raiz do projeto BuckMe, `docker compose up -d --build --wait` publica PostgreSQL em 5434, API em 8089 e frontend em 8081. O volume `buckme_buckme_pgdata` preserva os dados após reiniciar ou recriar os containers. O Flyway cria o esquema e o cadastro provisiona registros reais de conta e cartão.

| Variável | Finalidade |
| --- | --- |
| `PORT` | Porta HTTP. Padrão 8080. |
| `DB_URL`, `DB_USER`, `DB_PASS` | Conexão JDBC. O Compose aponta para `postgres:5432`. |
| `JWT_SECRET` | Material de assinatura do token. |
| `JWT_EXPIRATION_MS` | Validade do token. Padrão de 86.400.000 ms (24 h). |
| `CORS_ALLOWED_ORIGINS` | Origens separadas por vírgula. A configuração local inclui localhost:4200, localhost:8081 e 127.0.0.1:4200. |

## Testes e diagnóstico

Execute `./mvnw test` na raiz deste repositório. `BuckMeApiApplicationTests` cobre a inicialização do contexto. `BankingIntegrationTest` usa o perfil `test` e cobre o ciclo bancário, replay em BuckPix, progressão de tier e limite do dinheiro no bolso. `ApiErrorAndConcurrencyTest` chama a API por HTTP e cobre erros, replay e operações simultâneas. `PendingBuckPixTest` cobre criação, aceite, recusa, cancelamento e estorno de pendências. O endpoint público `GET /api/health` confirma que a aplicação responde e retorna `status`, `service` e `timestamp`.

Fontes: `pom.xml`, `src/main/resources/application.yml`, `src/test/` e `../docker-compose.yml`.
