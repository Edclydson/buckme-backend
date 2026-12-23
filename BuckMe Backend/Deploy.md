---
tags: [buckme, backend, deploy]
---
# Deploy

[[Início]] · [[Desenvolvimento local]]

A API roda no Render a partir do `Dockerfile`, com PostgreSQL no Neon. O passo a passo de criação dos serviços está em `DEPLOYMENT.md`, na raiz do repositório.

```mermaid
flowchart LR
    Repo[Repositório Git] --> Render[Render: buckme-api]
    Render -->|JDBC com SSL| Neon[(PostgreSQL no Neon)]
    Front[Frontend] -->|HTTPS| Render
```

## Configuração

`render.yaml` define o serviço no plano gratuito, região `ohio`, com verificação em `/api/health`.

| Variável | Origem em produção |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `prod`, fixo no `render.yaml`. |
| `DB_URL`, `DB_USER`, `DB_PASS` | Informadas no Render, com dados do Neon. |
| `JWT_SECRET` | Gerada pelo Render. |
| `CORS_ALLOWED_ORIGINS` | Origem pública do frontend, sem barra final. |

O perfil `prod` remove os valores padrão dessas variáveis, então a aplicação não inicia se uma delas faltar. `PORT` e `JWT_EXPIRATION_MS` mantêm os padrões de `application.yml`.

## Comportamento

- O Flyway aplica as migrações pendentes na inicialização.
- O build da imagem usa `-DskipTests`. Rode `./mvnw test` antes de publicar.
- No plano gratuito, serviço e banco suspendem por inatividade, e a primeira requisição pode demorar.
- Trocar `JWT_SECRET` invalida todos os tokens emitidos.

## Neon

`neon.ts` configura as branches do banco: branches novas que não sejam a padrão expiram em 7 dias. As dependências Node do repositório servem só a essa configuração.

Credenciais ficam no Render ou em `.env.local`, ignorado pelo Git. Não as registre neste vault.

Fontes: `DEPLOYMENT.md`, `render.yaml`, `Dockerfile`, `neon.ts` e `src/main/resources/application-prod.yml`.
