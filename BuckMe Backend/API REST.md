---
tags: [buckme, backend]
---
# API REST

[[Início]] · [[Payloads]] · [[Autenticação e segurança]] · [[Erros]] · [[Regras bancárias]]

Todos os caminhos abaixo começam em `/api`. Cadastro, login e health são públicos. Envie `Authorization: Bearer <token>` nas demais chamadas. Use JSON nas requisições com corpo.

| Método e rota após `/api` | Entrada | Sucesso |
| --- | --- | --- |
| GET `/health` | — | 200, estado e timestamp |
| POST `/auth/register` | `fullName`, `email`, `buckTag`, `password` | 201, `{token, user}` |
| POST `/auth/login` | `identifier` (e-mail ou BuckTag), `password` | 200, `{token, user}` |
| GET `/account/me` | — | 200, resumo da conta |
| GET `/account/lookup` | Query `q` com e-mail ou BuckTag | 200, nome, BuckTag, cor e label do tier |
| PATCH `/account/savings-lock` | `{locked}` | 200, resumo da conta |
| GET `/transactions` | Query `filter`, `page`, `size` | 200, extrato paginado |
| POST `/transactions/buckpix` | `{recipient, amount, description?}` | 200, resultado da operação |
| POST `/transactions/buck-yourself` | `{amount, description?}` | 200, resultado da operação |
| POST `/transactions/savings/withdraw` | `{amount, description?}` | 200, resultado da operação |
| POST `/transactions/atm/deposit` | `{amount, description?}` | 200, resultado da operação |
| POST `/transactions/atm/withdraw` | `{amount, description?}` | 200, resultado da operação |
| POST `/transactions/atm/payout` | `{amount}` | 200, resumo da conta |
| GET `/transactions/pending` | — | 200, lista de pendências abertas |
| GET `/transactions/pending/sent` | — | 200, envios que aguardam o destinatário |
| POST `/transactions/pending/{id}/cancel` | UUID na rota | 204, sem corpo |
| POST `/transactions/pending/{id}/claim` | UUID na rota | 200, resultado da operação |
| POST `/transactions/pending/{id}/decline` | UUID na rota | 204, sem corpo |
| GET `/card` | — | 200, cartão virtual |
| PATCH `/card/freeze` | `{frozen}` | 200, cartão virtual atualizado |
| PATCH `/card/limit` | `{spendingLimit}` | 200, cartão virtual atualizado |
| POST `/card/rotate-cvv` | — | 200, cartão virtual atualizado |

O resultado da operação contém `transaction`, `account`, `tierUpgraded`, `sfxCue` e `pending`. O extrato retorna `items`, `page`, `size`, `totalElements` e `totalPages`, do lançamento mais recente ao mais antigo. Os filtros são `ALL`, `IN`, `OUT`, `SAVINGS` e `ATM`. A página começa em zero e o tamanho padrão é 20, com máximo de 50.

| Filtro | Tipos de lançamento |
| --- | --- |
| `IN` | `BUCKPIX_RECEIVED`, `BUCKPIX_REFUNDED`, `ATM_DEPOSIT`, `SAVINGS_WITHDRAW`, `WELCOME_BONUS` |
| `OUT` | `BUCKPIX_SENT`, `ATM_WITHDRAW` |
| `SAVINGS` | `BUCK_YOURSELF`, `SAVINGS_WITHDRAW` |
| `ATM` | `ATM_DEPOSIT`, `ATM_WITHDRAW` |

Um filtro desconhecido equivale a `ALL`. Valores aceitam de 0,01 a 2.000.000,00 e `description` até 200 caracteres. O limite do cartão aceita de 100,00 até o teto do tier. BuckPix, Buck Yourself, saque de Savings e depósito/saque no ATM aceitam o cabeçalho opcional `Idempotency-Key`, descrito em [[Regras bancárias]].

## Exemplo

```bash
curl -X POST http://localhost:8089/api/transactions/buckpix \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: $(uuidgen)" \
  -d '{"recipient":"@bob","amount":50.00,"description":"Café"}'
```

## Erros

O tratamento centralizado retorna `ProblemDetail` para validação, credenciais inválidas e exceções de negócio, com `detail`, `errorCode` e `timestamp`. Exemplos incluem `RECIPIENT_NOT_FOUND` (404), `ALREADY_RESOLVED` (409), `INSUFFICIENT_FUNDS` (422) e `SAVINGS_LOCKED` (423). A lista completa está em [[Erros]]. A camada de segurança também pode retornar 401 quando falta autenticação.

Fontes: classes `*Controller.java`, `*Dtos.java`, `SecurityConfig.java` e `GlobalExceptionHandler.java` em `src/main/java/com/buckme/`.
