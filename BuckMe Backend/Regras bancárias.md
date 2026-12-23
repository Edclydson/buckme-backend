---
tags: [buckme, backend]
---
# Regras bancárias

[[Início]] · [[API REST]] · [[Arquitetura e dados]] · [[Pontos de atenção]]

## Conta e tiers

O cadastro cria uma conta com bônus de $2.500 em Checking e $1.500 em Pocket Cash, além de um cartão virtual. A poupança determina a progressão de tier. O código mantém o tier já conquistado após retiradas.

| Tier | Saldo para desbloquear | Teto de Checking |
| --- | ---: | ---: |
| STARTER | $0 | $15.000 |
| HUSTLER | $10.000 | $100.000 |
| VICE_VIP | $50.000 | $500.000 |
| PREMIUM_BLACK | $250.000 | $2.000.000 |

Buck Yourself move dinheiro de Checking para Family Savings e pode promover o tier. O saque exige cofre destravado, saldo suficiente em Savings e espaço em Checking. O cartão aceita mudança de limite até o teto de Checking do tier, congelamento e rotação de CVV. O backend indica o visual Black Card a partir do tier PREMIUM_BLACK.

## BuckPix e pendências

BuckPix localiza o destinatário por BuckTag ou e-mail e valida que a conta de destino é distinta. Em uma transação de banco, o serviço bloqueia as duas contas em ordem de UUID, verifica o saldo de origem e debita o remetente. O que acontece depois depende do teto de Checking do destinatário:

- **Cabe no teto:** credita o destinatário e grava `BUCKPIX_SENT` e `BUCKPIX_RECEIVED`.
- **Ultrapassa o teto:** grava só `BUCKPIX_SENT` e cria uma pendência com o valor total. A resposta traz `pending: true`.

O destinatário resolve a pendência:

- **Aceitar** credita a Checking e grava `BUCKPIX_RECEIVED`. Só funciona quando houver espaço, seja por movimentar o saldo, seja por subir de tier; até lá devolve `CHECKING_LIMIT_EXCEEDED` e a pendência continua aberta. O crédito não é automático.
- **Recusar** devolve o valor ao remetente.

O remetente pode **cancelar** enquanto a pendência estiver aberta, o que também devolve o valor a ele. Pendências não expiram.

A devolução respeita o teto do remetente:

- **Cabe no teto:** credita a Checking e grava `BUCKPIX_REFUNDED`.
- **Ultrapassa o teto:** cria uma pendência do tipo `REFUND` para o remetente. Ele a aceita quando tiver espaço, e só então `BUCKPIX_REFUNDED` é gravado. Ela não pode ser recusada nem cancelada, pois o dinheiro já é dele.

Aceitar uma pendência resolvida, ou cancelar uma já aceita ou recusada, retorna conflito. Repetir a recusa ou o cancelamento não tem efeito.

## ATM

Depósito move Pocket Cash para Checking e respeita o teto do tier. Saque move Checking para Pocket Cash e respeita o teto de $20.000 no bolso. Street Payout soma dinheiro ao bolso, limitado a $15.000 por operação e ao teto do bolso, e retorna o resumo da conta.

## Idempotência

BuckPix, Buck Yourself, saque de Savings e depósito/saque no ATM aceitam `Idempotency-Key`. O backend combina a chave com o identificador do usuário e a guarda em uma coluna única do lançamento.

- Repetir a chave devolve o lançamento original e o resumo atual da conta, sem mover dinheiro de novo.
- A consulta ocorre depois do bloqueio da conta, então requisições simultâneas com a mesma chave também são seguras.
- Usar a chave com outro tipo de operação, valor ou destinatário devolve 409 `IDEMPOTENCY_KEY_REUSED`. Diferença só na descrição é ignorada.
- A chave usa no máximo 80 caracteres; o excedente é descartado.

Fontes: `BankingService.java`, `Account.java`, `AccountTier.java`, `CardService.java` e `AuthService.java` em `src/main/java/com/buckme/`.
