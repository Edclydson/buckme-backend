---
tags: [buckme, backend]
---
# Arquitetura e dados

[[Início]] · [[Autenticação e segurança]] · [[Regras bancárias]]

```mermaid
flowchart LR
    Web[Angular] --> HTTP[Spring MVC e Spring Security]
    HTTP --> Services[Serviços de aplicação]
    Services --> Repos[Spring Data JPA]
    Repos --> DB[(PostgreSQL)]
    Flyway --> DB
```

O filtro JWT resolve o usuário autenticado e expõe um `BuckMePrincipal`. Os controllers validam DTOs, recebem a identidade autenticada e chamam os serviços. Os serviços verificam as regras de negócio, atualizam o estado em transações e montam os DTOs de resposta.

| Pacote em `com.buckme` | Responsabilidade |
| --- | --- |
| `auth`, `user` | Cadastro, login, emissão e leitura de JWT, BCrypt e persistência de usuários. |
| `account` | Conta, resumo de saldos, busca de destinatário, trava e faixas de poupança. |
| `transaction` | BuckPix, operações internas, ATM, extrato e resolução de pendências. |
| `card` | Consulta e configuração do cartão virtual. |
| `common` | Health e tratamento de exceções. |

## Persistência

```mermaid
erDiagram
    USERS ||--o| ACCOUNTS : possui
    ACCOUNTS ||--o| VIRTUAL_CARDS : possui
    ACCOUNTS ||--o{ TRANSACTIONS : registra
    ACCOUNTS o|--o{ TRANSACTIONS : contraparte
    ACCOUNTS ||--o{ PENDING_TRANSACTIONS : recebe
    TRANSACTIONS o|--o{ PENDING_TRANSACTIONS : origina
```

| Tabela | Dados principais |
| --- | --- |
| `users` | Identidade, e-mail e BuckTag únicos, hash da senha e avatar. |
| `accounts` | Número único, saldos de Checking e Savings, Pocket Cash, trava, tier e versão. |
| `virtual_cards` | Cartão vinculado a uma conta, validade, CVV, congelamento e limite. |
| `transactions` | Conta titular, contraparte opcional, tipo, direção, valor, saldo posterior e chave de idempotência opcional com restrição de unicidade. |
| `pending_transactions` | Destinatário, dados de apresentação do remetente, valor, status e timestamps. |

As chaves primárias são UUID. Valores monetários usam `BigDecimal` no Java e `NUMERIC(19,2)` no banco. O Flyway cria as quatro tabelas iniciais em `V1__init_schema.sql` e adiciona pendências em `V2__pending_transactions.sql`. `V3__widen_card_holder_name.sql` amplia o nome no cartão para 120 caracteres. `V4__pending_origin_transaction.sql` liga a pendência ao débito que a originou. `V5__pending_refunds.sql` distingue envio de estorno. O Hibernate valida o esquema. Para alterações, adicione uma migração versionada e confira o mapeamento JPA correspondente.

Fontes: `src/main/java/com/buckme/` e `src/main/resources/db/migration/`.
