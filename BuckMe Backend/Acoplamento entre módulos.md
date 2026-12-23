---
tags: [buckme, backend, arquitetura, migração]
---
# Acoplamento entre módulos

[[Início]] · [[Arquitetura e dados]] · [[Mapa de processos]] · [[Migração de arquitetura]]

Dependências atuais entre pacotes, extraídas dos `import`. Todos usam `common`, omitido no diagrama.

```mermaid
flowchart TD
    auth -->|cria conta| account
    auth -->|cria cartão| card
    auth -->|grava bônus| transaction
    auth --> user
    account -->|entidade User| user
    account -->|principal, sanitizeTag| auth
    card -->|entidade Account, tier| account
    card -->|principal| auth
    transaction -->|entidade, repositório, DTOs| account
    transaction -->|principal, sanitizeTag| auth
```

Há três ciclos: `auth ↔ account`, `auth ↔ card` e `auth ↔ transaction`. O pacote `auth` participa de todos.

| Causa | Onde | Correção |
| --- | --- | --- |
| Cadastro grava nas tabelas de todos os módulos | `AuthService.register` | Mover para um caso de uso de onboarding que chame a API de cada módulo |
| `BuckMePrincipal` fica em `auth` | Todos os controllers protegidos | Mover para um módulo compartilhado de segurança |
| `sanitizeTag` é estático em `AuthService` | `AccountService`, `BankingService` | Criar um tipo `BuckTag` compartilhado |
| `transaction` altera a entidade `Account` diretamente | `BankingService` | Unir conta e lançamentos em um módulo só |
| `card` recebe a entidade `Account` | `CardService`, `VirtualCard` | Guardar `accountId` e consultar tier por interface |
| `Account` navega até `User` | `AccountSummary`, busca de destinatário | Guardar `userId`; obter nome e BuckTag por interface ou cópia local |

## Tabelas e chaves estrangeiras

| Tabela | Dono proposto | Quem acessa hoje | FK que cruza módulos |
| --- | --- | --- | --- |
| `users` | identity | auth, account, card, transaction | — |
| `accounts` | banking | auth, account, card, transaction | `user_id` → `users` |
| `transactions` | banking | auth, transaction | — |
| `pending_transactions` | banking | transaction | — |
| `virtual_cards` | card | auth, card | `account_id` → `accounts` |

Fontes: `import` das classes em `src/main/java/com/buckme/` e `src/main/resources/db/migration/`.
