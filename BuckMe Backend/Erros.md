---
tags: [buckme, backend, api]
---
# Erros

[[Início]] · [[API REST]] · [[Regras bancárias]]

`GlobalExceptionHandler` devolve `ProblemDetail`. Clientes devem decidir pelo `errorCode`, já que `detail` é texto para exibição.

```json
{
  "type": "https://buckme.vc/errors/insufficient_funds",
  "title": "INSUFFICIENT_FUNDS",
  "status": 422,
  "detail": "Insufficient Checking balance. Hit an ATM or hustle harder.",
  "errorCode": "INSUFFICIENT_FUNDS",
  "timestamp": "2026-12-23T12:00:00Z"
}
```

| Status | `errorCode` | Quando ocorre |
| --- | --- | --- |
| 400 | `VALIDATION_ERROR` | Campo do corpo inválido; `detail` lista os campos. |
| 400 | `BAD_REQUEST` | JSON malformado, UUID inválido ou parâmetro ausente. |
| 400 | `INVALID_AMOUNT` | Valor ausente, zero ou negativo no serviço. |
| 400 | `SELF_TRANSFER` | BuckPix para a própria conta. |
| 400 | `PAYOUT_TOO_HIGH` | Street Payout acima de $15.000. |
| 401 | `INVALID_CREDENTIALS` | Login recusado. |
| 404 | `ACCOUNT_NOT_FOUND` | Usuário do token sem conta. |
| 404 | `RECIPIENT_NOT_FOUND` | BuckTag ou e-mail sem conta. |
| 404 | `CARD_NOT_FOUND` | Conta sem cartão virtual. |
| 404 | `PENDING_NOT_FOUND` | Pendência inexistente ou de outra conta; também no cancelamento por quem não a enviou. |
| 404 | `NOT_FOUND` | Rota inexistente. |
| 405 | `METHOD_NOT_ALLOWED` | Método não suportado pela rota. |
| 409 | `EMAIL_IN_USE` | E-mail já cadastrado. |
| 409 | `BUCKTAG_TAKEN` | BuckTag já cadastrada. |
| 409 | `ALREADY_RESOLVED` | Aceite de pendência já resolvida, ou cancelamento de uma já aceita ou recusada. |
| 409 | `IDEMPOTENCY_KEY_REUSED` | Chave já usada com outro tipo, valor ou destinatário. |
| 409 | `REFUND_NOT_DECLINABLE` | Tentativa de recusar o próprio estorno. |
| 409 | `DATA_CONFLICT` | Violação de restrição do banco. |
| 409 | `CONCURRENT_UPDATE` | Conflito com outra operação simultânea. |
| 422 | `INSUFFICIENT_FUNDS` | Checking insuficiente. |
| 422 | `INSUFFICIENT_SAVINGS` | Savings insuficiente. |
| 422 | `INSUFFICIENT_POCKET_CASH` | Pocket Cash insuficiente. |
| 422 | `CHECKING_LIMIT_EXCEEDED` | Operação passaria do teto de Checking do tier. |
| 422 | `POCKET_LIMIT_EXCEEDED` | Pocket Cash passaria de $20.000. |
| 422 | `CARD_LIMIT_EXCEEDS_TIER` | Limite do cartão acima do teto do tier. |
| 423 | `SAVINGS_LOCKED` | Saque com o cofre travado. |
| 500 | `INTERNAL_ERROR` | Falha inesperada; detalhes só no log. |

Outros erros do Spring MVC usam o nome do status HTTP como `errorCode`.

## 401 com corpo vazio

O 401 por token ausente ou inválido vem do Spring Security e **não** traz `ProblemDetail`. O frontend encerra a sessão ao recebê-lo, e o app o interpreta como `SESSION_EXPIRED`. Por isso nenhum outro erro deve usar 401, exceto `INVALID_CREDENTIALS` no login.

Sem token, uma rota inexistente também responde 401.

Para criar um erro de negócio, lance `BuckMeException` com status, código e mensagem, e acrescente o código a esta tabela.

Fontes: `src/main/java/com/buckme/common/` e os serviços de cada pacote.
