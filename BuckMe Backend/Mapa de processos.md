---
tags: [buckme, backend, processos]
---
# Mapa de processos

[[Início]] · [[Fluxos]] · [[Payloads]] · [[Acoplamento entre módulos]]

Cada processo com o que lê, grava e bloqueia. Escritas em tabelas de mais de um módulo na mesma transação são o principal obstáculo para separar serviços.

| Processo | Serviço | Lê | Grava | Bloqueio | Replay por chave |
| --- | --- | --- | --- | --- | --- |
| Cadastro | `AuthService` | `users` | `users`, `accounts`, `virtual_cards`, `transactions` | — | — |
| Login | `AuthService` | `users` | — | — | — |
| Consultar conta | `AccountService` | `accounts`, `users` | — | — | — |
| Buscar destinatário | `AccountService` | `accounts`, `users` | — | — | — |
| Travar poupança | `AccountService` | `accounts`, `users` | `accounts` | 1 conta | — |
| BuckPix | `BankingService` | `accounts`, `users`, `transactions` | `accounts` (1 ou 2), `transactions` (1 ou 2), `pending_transactions` se acima do teto | 2 contas | Sim |
| Buck Yourself | `BankingService` | `accounts`, `users`, `transactions` | `accounts`, `transactions` | 1 conta | Sim |
| Sacar da poupança | `BankingService` | `accounts`, `users`, `transactions` | `accounts`, `transactions` | 1 conta | Sim |
| Depositar no ATM | `BankingService` | `accounts`, `users`, `transactions` | `accounts`, `transactions` | 1 conta | Sim |
| Sacar no ATM | `BankingService` | `accounts`, `users`, `transactions` | `accounts`, `transactions` | 1 conta | Sim |
| Street Payout | `BankingService` | `accounts`, `users` | `accounts` | 1 conta | Não aceita chave |
| Extrato | `BankingService` | `accounts`, `users`, `transactions` | — | — | — |
| Listar pendências | `BankingService` | `accounts`, `users`, `pending_transactions` | — | — | — |
| Aceitar pendência | `BankingService` | `accounts`, `users`, `pending_transactions` | `accounts`, `pending_transactions`, `transactions` | 1 conta | 409 ao repetir |
| Recusar pendência | `BankingService` | `accounts`, `users`, `pending_transactions`, `transactions` | `pending_transactions`; `accounts` e `transactions` se o estorno couber | 2 contas | 204 ao repetir |
| Listar envios pendentes | `BankingService` | `accounts`, `users`, `transactions`, `pending_transactions` | — | — | — |
| Cancelar pendência | `BankingService` | `accounts`, `users`, `pending_transactions`, `transactions` | `pending_transactions`; `accounts` e `transactions` se o estorno couber | 2 contas | 204 ao repetir |
| Consultar cartão | `CardService` | `virtual_cards`, `accounts`, `users` | — | — | — |
| Alterar cartão | `CardService` | `virtual_cards`, `accounts`, `users` | `virtual_cards` | — | — |

## Consumidores

O frontend Angular (`bank.service.ts`, `auth.service.ts`) e o app Flutter (`buckme_api.dart`) usam as rotas de negócio, com duas exceções: o app não faz cadastro, e nenhum dos dois usa ainda as rotas de envios pendentes e cancelamento. Mudanças de contrato exigem atualizar os dois, e versões antigas do app podem continuar instaladas.

## Invariantes

Regras que qualquer arquitetura futura precisa preservar:

1. Toda alteração de Checking ou Savings grava lançamento na mesma transação.
2. BuckPix debita o remetente e, na mesma transação, credita o destinatário ou cria a pendência; ou não faz nada.
3. Nenhum saldo fica negativo.
4. Checking não ultrapassa o teto do tier, nem por estorno; Pocket Cash não ultrapassa $20.000.
5. O tier nunca regride.
6. Uma pendência credita o destinatário ou estorna o remetente, uma única vez.
7. Uma chave de idempotência produz no máximo um lançamento.
8. Todo usuário cadastrado tem uma conta e um cartão.

Só as invariantes 7 (restrição única) e parte da 8 (vínculos únicos) têm apoio no esquema. As demais dependem do código: não há `CHECK` de saldo no banco.
