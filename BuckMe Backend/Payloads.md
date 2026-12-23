---
tags: [buckme, backend, api, contrato]
---
# Payloads

[[Início]] · [[API REST]] · [[Fluxos]] · [[Erros]]

Exemplos capturados da API em execução em 23/12/2026, com o perfil `test` (H2). Os campos `pending` e `kind` e as rotas de envio pendente e cancelamento foram acrescentados depois, conforme o código. Tokens foram substituídos por `<jwt>`; os dados são fictícios. Esta nota é a referência de contrato: numa migração, estas respostas não devem mudar para os clientes.

## Convenções

- Corpo em JSON, campos em `camelCase`, IDs em UUID.
- Valores monetários são **números** JSON com duas casas. Clientes devem evitar aritmética de ponto flutuante com eles.
- Datas em ISO-8601 UTC, com fração de segundo de precisão variável.
- 🔑 indica que a rota aceita o cabeçalho opcional `Idempotency-Key` e pode devolver `IDEMPOTENCY_KEY_REUSED`.
- Exceto cadastro, login e health, toda rota exige `Authorization: Bearer <jwt>`.

## Tipos compartilhados

### AccountSummary

Devolvido por `/account/me`, `/account/savings-lock`, `/transactions/atm/payout` e dentro de `OperationResult`.

```json
{
  "accountId": "89d10f46-68d7-47eb-b7da-d84017313570",
  "accountNumber": "BM-866955-3",
  "fullName": "Jason Duval",
  "email": "jason@buckme.vc",
  "buckTag": "jason",
  "avatarColor": "#00D9F5",
  "checkingBalance": 2500.00,
  "checkingLimit": 15000.00,
  "savingsBalance": 0.00,
  "savingsLocked": true,
  "pocketCash": 1500.00,
  "pocketCashLimit": 20000.00,
  "tier": "STARTER",
  "tierLabel": "Chapter 1 · Starter",
  "tierPerk": "Basic Leonida Checking",
  "nextTier": "HUSTLER",
  "nextTierLabel": "Chapter 2 · Hustler",
  "nextTierRequiredSavings": 10000.00
}
```

`nextTier`, `nextTierLabel` e `nextTierRequiredSavings` são `null` no tier `PREMIUM_BLACK`.

### OperationResult

Devolvido pelas operações que movimentam saldo, exceto Street Payout. Nos exemplos abaixo, `"<AccountSummary>"` representa o objeto anterior.

| Campo | Tipo | Observação |
| --- | --- | --- |
| `transaction.type` | enum | `BUCKPIX_SENT`, `BUCKPIX_RECEIVED`, `BUCKPIX_REFUNDED`, `BUCK_YOURSELF`, `SAVINGS_WITHDRAW`, `ATM_DEPOSIT`, `ATM_WITHDRAW`, `WELCOME_BONUS` |
| `transaction.direction` | enum | `CREDIT`, `DEBIT`, `INTERNAL` |
| `transaction.balanceAfter` | número | Sempre o saldo de Checking após a operação |
| `account` | objeto | `AccountSummary` já atualizado |
| `tierUpgraded` | booleano | `true` só quando Buck Yourself promove o tier |
| `pending` | booleano | `true` só em BuckPix retido como pendência |
| `sfxCue` | string | `transfer`, `deposit`, `buck_yourself` ou `tier_up` |

### VirtualCard

```json
{
  "id": "4050c74c-e3f1-4ed7-b0be-9dca8aea7a04",
  "holderName": "JASON DUVAL",
  "cardNumber": "4690 9240 7732 9762",
  "maskedNumber": "4690 •••• •••• 9762",
  "cvv": "128",
  "expiryMonth": 12,
  "expiryYear": 2031,
  "spendingLimit": 5000.00,
  "frozen": false,
  "blackCard": false,
  "tierLabel": "Chapter 2 · Hustler"
}
```

`blackCard` é `true` apenas no tier `PREMIUM_BLACK`.

## Autenticação

### POST /api/auth/register

```json
{
  "fullName": "Jason Duval",
  "email": "jason@buckme.vc",
  "buckTag": "jason",
  "password": "Secret123!"
}
```

Resposta **201**:

```json
{
  "token": "<jwt>",
  "user": {
    "id": "fc6cfd7b-e2d3-49a4-b237-852e8a1f8dd0",
    "fullName": "Jason Duval",
    "email": "jason@buckme.vc",
    "buckTag": "jason",
    "avatarColor": "#00D9F5"
  }
}
```

Erros: `VALIDATION_ERROR`, `EMAIL_IN_USE`, `BUCKTAG_TAKEN`.

### POST /api/auth/login

```json
{
  "identifier": "@jason",
  "password": "Secret123!"
}
```

Resposta **200**: igual à do cadastro. Erros: `VALIDATION_ERROR`, `INVALID_CREDENTIALS`.

## Conta

### GET /api/account/me

Sem corpo. Resposta **200**: `AccountSummary`. Erro: `ACCOUNT_NOT_FOUND`.

### GET /api/account/lookup?q=lucia

`q` aceita BuckTag, com ou sem `@`, ou e-mail. Resposta **200**:

```json
{
  "fullName": "Lucia Caminos",
  "buckTag": "lucia",
  "avatarColor": "#00D9F5",
  "tierLabel": "Chapter 1 · Starter"
}
```

Erro: `RECIPIENT_NOT_FOUND`.

### PATCH /api/account/savings-lock

```json
{
  "locked": false
}
```

Resposta **200**: `AccountSummary` com `savingsLocked` atualizado. Erro: `ACCOUNT_NOT_FOUND`.

## Transações

Nas operações de valor, `amount` é obrigatório, entre 0.01 e 2000000.00, e `description` é opcional, com até 200 caracteres.

### POST /api/transactions/buckpix 🔑

```json
{
  "recipient": "@lucia",
  "amount": 50.00,
  "description": "Cafe"
}
```

Resposta **200**:

```json
{
  "transaction": {
    "id": "5eafeb73-b8e6-4bbf-9dd7-54f57f839a86",
    "type": "BUCKPIX_SENT",
    "direction": "DEBIT",
    "amount": 50.00,
    "balanceAfter": 2450.00,
    "counterpartyTag": "lucia",
    "counterpartyName": "Lucia Caminos",
    "description": "Cafe",
    "createdAt": "2026-12-23T12:16:47.597142748Z"
  },
  "account": "<AccountSummary>",
  "tierUpgraded": false,
  "sfxCue": "transfer",
  "pending": false
}
```

Erros: `VALIDATION_ERROR`, `RECIPIENT_NOT_FOUND`, `SELF_TRANSFER`, `INSUFFICIENT_FUNDS`.

Se o valor ultrapassar o teto do destinatário, a resposta continua 200, com `"pending": true`: o remetente é debitado e o destinatário recebe uma pendência.

### POST /api/transactions/buck-yourself 🔑

```json
{
  "amount": 10000.00
}
```

Resposta **200**:

```json
{
  "transaction": {
    "id": "04fb70e1-68db-4585-817c-a866a4ba18a2",
    "type": "BUCK_YOURSELF",
    "direction": "INTERNAL",
    "amount": 10000.00,
    "balanceAfter": 2350.00,
    "counterpartyTag": "family.savings",
    "counterpartyName": "Family Savings Vault",
    "description": "Buck Yourself · Family Savings deposit",
    "createdAt": "2026-12-23T12:16:47.642555343Z"
  },
  "account": "<AccountSummary>",
  "tierUpgraded": true,
  "sfxCue": "tier_up",
  "pending": false
}
```

Erros: `VALIDATION_ERROR`, `INSUFFICIENT_FUNDS`.

### POST /api/transactions/savings/withdraw 🔑

```json
{
  "amount": 100.00
}
```

Resposta **200**:

```json
{
  "transaction": {
    "id": "0bf35511-a430-42e1-b8e1-3ee06c14817f",
    "type": "SAVINGS_WITHDRAW",
    "direction": "CREDIT",
    "amount": 100.00,
    "balanceAfter": 2450.00,
    "counterpartyTag": "family.savings",
    "counterpartyName": "Family Savings Vault",
    "description": "Emergency withdrawal from Family Savings",
    "createdAt": "2026-12-23T12:16:47.665502083Z"
  },
  "account": "<AccountSummary>",
  "tierUpgraded": false,
  "sfxCue": "deposit",
  "pending": false
}
```

Sem `description`, usa o texto padrão do exemplo. Erros: `VALIDATION_ERROR`, `SAVINGS_LOCKED`, `INSUFFICIENT_SAVINGS`, `CHECKING_LIMIT_EXCEEDED`.

### POST /api/transactions/atm/deposit 🔑

```json
{
  "amount": 10000.00
}
```

Resposta **200**:

```json
{
  "transaction": {
    "id": "0ae98bd5-83ae-4f00-8747-856ce007eff0",
    "type": "ATM_DEPOSIT",
    "direction": "CREDIT",
    "amount": 10000.00,
    "balanceAfter": 12450.00,
    "counterpartyTag": "leonida.atm",
    "counterpartyName": "Leonida ATM #407",
    "description": "Cash deposited from pocket via ATM",
    "createdAt": "2026-12-23T12:16:47.629194411Z"
  },
  "account": "<AccountSummary>",
  "tierUpgraded": false,
  "sfxCue": "deposit",
  "pending": false
}
```

Sem `description`, usa o texto padrão do exemplo. Erros: `VALIDATION_ERROR`, `INSUFFICIENT_POCKET_CASH`, `CHECKING_LIMIT_EXCEEDED`.

### POST /api/transactions/atm/withdraw 🔑

```json
{
  "amount": 100.00
}
```

Resposta **200**:

```json
{
  "transaction": {
    "id": "e292eb41-13e2-402e-9edd-fccdcbeef3c6",
    "type": "ATM_WITHDRAW",
    "direction": "DEBIT",
    "amount": 100.00,
    "balanceAfter": 12350.00,
    "counterpartyTag": "leonida.atm",
    "counterpartyName": "Leonida ATM #407",
    "description": "Cash withdrawn to pocket via ATM",
    "createdAt": "2026-12-23T12:16:47.635857770Z"
  },
  "account": "<AccountSummary>",
  "tierUpgraded": false,
  "sfxCue": "transfer",
  "pending": false
}
```

Sem `description`, usa o texto padrão do exemplo. Erros: `VALIDATION_ERROR`, `INSUFFICIENT_FUNDS`, `POCKET_LIMIT_EXCEEDED`.

### POST /api/transactions/atm/payout

```json
{
  "amount": 10000.00
}
```

Resposta **200**: `AccountSummary`, com `pocketCash` atualizado. Não gera lançamento. Erros: `VALIDATION_ERROR`, `PAYOUT_TOO_HIGH`, `POCKET_LIMIT_EXCEEDED`.

### GET /api/transactions?filter=SAVINGS&page=0&size=2

Resposta **200**:

```json
{
  "items": [
    {
      "id": "0bf35511-a430-42e1-b8e1-3ee06c14817f",
      "type": "SAVINGS_WITHDRAW",
      "direction": "CREDIT",
      "amount": 100.00,
      "balanceAfter": 2450.00,
      "counterpartyTag": "family.savings",
      "counterpartyName": "Family Savings Vault",
      "description": "Emergency withdrawal from Family Savings",
      "createdAt": "2026-12-23T12:16:47.665502Z"
    },
    {
      "id": "04fb70e1-68db-4585-817c-a866a4ba18a2",
      "type": "BUCK_YOURSELF",
      "direction": "INTERNAL",
      "amount": 10000.00,
      "balanceAfter": 2350.00,
      "counterpartyTag": "family.savings",
      "counterpartyName": "Family Savings Vault",
      "description": "Buck Yourself · Family Savings deposit",
      "createdAt": "2026-12-23T12:16:47.642555Z"
    }
  ],
  "page": 0,
  "size": 2,
  "totalElements": 2,
  "totalPages": 1
}
```

### GET /api/transactions/pending

Resposta **200**, somente com pendências em `PENDING`:

```json
[
  {
    "id": "27e34390-b02a-47ca-b507-8b965c917b8b",
    "kind": "TRANSFER",
    "senderName": "Lucia Caminos",
    "senderTag": "lucia",
    "senderAvatarColor": "#FF2E93",
    "amount": 250.00,
    "description": "Vice City gig",
    "status": "PENDING",
    "createdAt": "2026-12-23T12:16:47.718411Z"
  }
]
```

`kind` é `TRANSFER` ou `REFUND`. No `REFUND`, os campos `sender*` trazem o destinatário original, de quem o dinheiro está voltando.

### GET /api/transactions/pending/sent

BuckPix enviados que ainda aguardam o destinatário. Resposta **200**:

```json
[
  {
    "id": "27e34390-b02a-47ca-b507-8b965c917b8b",
    "recipientName": "Lucia Caminos",
    "recipientTag": "lucia",
    "recipientAvatarColor": "#FF2E93",
    "amount": 250.00,
    "description": "Vice City gig",
    "status": "PENDING",
    "createdAt": "2026-12-23T12:16:47.718411Z"
  }
]
```

### POST /api/transactions/pending/{id}/cancel

Só o remetente pode cancelar. Sem corpo. Resposta **204**, vazia, também ao repetir. Erros: `PENDING_NOT_FOUND`, `ALREADY_RESOLVED`.

### POST /api/transactions/pending/{id}/claim

Sem corpo. Resposta **200**:

```json
{
  "transaction": {
    "id": "4337bf26-332e-40ec-b858-6fcedccf5598",
    "type": "BUCKPIX_RECEIVED",
    "direction": "CREDIT",
    "amount": 250.00,
    "balanceAfter": 2700.00,
    "counterpartyTag": "lucia",
    "counterpartyName": "Lucia Caminos",
    "description": "Vice City gig",
    "createdAt": "2026-12-23T12:16:47.734603880Z"
  },
  "account": "<AccountSummary>",
  "tierUpgraded": false,
  "sfxCue": "deposit",
  "pending": false
}
```

Erros: `PENDING_NOT_FOUND`, `ALREADY_RESOLVED`, `CHECKING_LIMIT_EXCEEDED`.

### POST /api/transactions/pending/{id}/decline

Sem corpo. Devolve o valor ao remetente. Resposta **204**, vazia. Também devolve 204 se a pendência já estiver resolvida, sem alterá-la. Erros: `PENDING_NOT_FOUND`, `REFUND_NOT_DECLINABLE`.

## Cartão

Todas as rotas devolvem **200** com `VirtualCard` e podem retornar `ACCOUNT_NOT_FOUND` ou `CARD_NOT_FOUND`.

| Rota | Request | Erros adicionais |
| --- | --- | --- |
| GET `/api/card` | — | — |
| PATCH `/api/card/freeze` | `{"frozen": true}` | — |
| PATCH `/api/card/limit` | `{"spendingLimit": 8000.00}` | `VALIDATION_ERROR`, `CARD_LIMIT_EXCEEDS_TIER` |
| POST `/api/card/rotate-cvv` | — | — |

## Health

### GET /api/health

```json
{
  "service": "BuckMe Leonida Core Banking",
  "timestamp": "2026-12-23T12:16:47.517818090Z",
  "status": "UP"
}
```

## Erros

Erro de negócio (**423**):

```json
{
  "detail": "Family Savings Vault is locked! Unlock it in Family Savings settings if you really need emergency cash.",
  "status": 423,
  "title": "SAVINGS_LOCKED",
  "type": "https://buckme.vc/errors/savings_locked",
  "errorCode": "SAVINGS_LOCKED",
  "timestamp": "2026-12-23T12:16:47.651385163Z"
}
```

Erro de validação (**400**), sem o campo `type`:

```json
{
  "detail": "recipient: não deve estar em branco; amount: deve ser maior que ou igual a 0.01",
  "status": 400,
  "title": "VALIDATION_ERROR",
  "errorCode": "VALIDATION_ERROR",
  "timestamp": "2026-12-23T12:16:48.011496864Z"
}
```

O texto de validação varia com o idioma; use `errorCode`. A lista completa, e o caso do 401 vazio, estão em [[Erros]].
