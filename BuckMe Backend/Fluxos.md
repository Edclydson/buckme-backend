---
tags: [buckme, backend, fluxos]
---
# Fluxos

[[Início]] · [[Mapa de processos]] · [[Payloads]] · [[Regras bancárias]]

Fluxos do sistema atual. Cada bloco "transação" é uma única transação de banco: qualquer erro reverte tudo. A validação do token, comum às rotas protegidas, está em [[Autenticação e segurança]].

## Cadastro

```mermaid
sequenceDiagram
    actor U as Usuário
    participant A as AuthService
    participant DB as PostgreSQL
    participant J as JwtService
    U->>A: POST /auth/register
    A->>A: Normaliza e-mail e BuckTag
    rect rgba(120, 160, 255, 0.15)
        Note over A,DB: Transação
        A->>DB: E-mail ou BuckTag já existe?
        alt já existe
            A-->>U: 409 EMAIL_IN_USE ou BUCKTAG_TAKEN
        else disponível
            A->>DB: INSERT users
            A->>DB: INSERT accounts (Checking 2.500, Pocket 1.500)
            A->>DB: INSERT virtual_cards (limite 5.000)
            A->>DB: INSERT transactions (WELCOME_BONUS)
            A->>J: Gera token
        end
    end
    A-->>U: 201 com token e user
```

## Login

```mermaid
flowchart TD
    I[POST /auth/login] --> E{E-mail encontrado?}
    E -->|sim| P{Senha confere?}
    E -->|não| T{BuckTag encontrada?}
    T -->|sim| P
    T -->|não| X[401 INVALID_CREDENTIALS]
    P -->|não| X
    P -->|sim| K[200 com token e user]
```

## BuckPix

```mermaid
sequenceDiagram
    actor U as Remetente
    participant B as BankingService
    participant DB as PostgreSQL
    U->>B: POST /transactions/buckpix
    rect rgba(120, 160, 255, 0.15)
        Note over B,DB: Transação
        B->>DB: Localiza os IDs de remetente e destinatário
        Note over B: 404 RECIPIENT_NOT_FOUND ou 400 SELF_TRANSFER
        B->>DB: Bloqueia as duas contas, menor UUID primeiro
        opt com Idempotency-Key
            B->>DB: Busca lançamento pela chave
            Note over B,U: Mesma operação: devolve o original. Outra: 409 IDEMPOTENCY_KEY_REUSED
        end
        Note over B: 422 INSUFFICIENT_FUNDS
        B->>DB: Debita remetente e grava BUCKPIX_SENT
        alt cabe no teto do destinatário
            B->>DB: Credita destinatário e grava BUCKPIX_RECEIVED
        else ultrapassa o teto
            B->>DB: INSERT pending_transactions
        end
    end
    B-->>U: 200 OperationResult com pending
```

A busca inicial lê só os IDs: as contas são carregadas já com bloqueio, para não operar sobre uma versão antiga. O bloqueio em ordem fixa evita deadlock quando duas contas transferem uma para a outra ao mesmo tempo. O destinatário não é notificado: ele vê o crédito ao consultar a conta.

## Buck Yourself

```mermaid
flowchart TD
    I[POST /transactions/buck-yourself] --> L[Bloqueia a conta]
    L --> K{Chave já usada?}
    K -->|na mesma operação| R[200 com lançamento original]
    K -->|em outra| Y[409 IDEMPOTENCY_KEY_REUSED]
    K -->|não| F{Checking suficiente?}
    F -->|não| X[422 INSUFFICIENT_FUNDS]
    F -->|sim| M[Checking diminui, Savings aumenta]
    M --> T{Savings atinge tier superior?}
    T -->|sim| UP[Promove tier: sfxCue tier_up]
    T -->|não| S[Mantém tier: sfxCue buck_yourself]
    UP --> G[Grava BUCK_YOURSELF]
    S --> G
    G --> O[200 OperationResult]
```

## Saque da poupança

```mermaid
flowchart TD
    I[POST /transactions/savings/withdraw] --> L[Bloqueia a conta]
    L --> K{Chave já usada?}
    K -->|na mesma operação| R[200 com lançamento original]
    K -->|em outra| Y[409 IDEMPOTENCY_KEY_REUSED]
    K -->|não| C{Cofre travado?}
    C -->|sim| X1[423 SAVINGS_LOCKED]
    C -->|não| S{Savings suficiente?}
    S -->|não| X2[422 INSUFFICIENT_SAVINGS]
    S -->|sim| T{Cabe no teto de Checking?}
    T -->|não| X3[422 CHECKING_LIMIT_EXCEEDED]
    T -->|sim| M[Savings diminui, Checking aumenta]
    M --> G[Grava SAVINGS_WITHDRAW]
    G --> O[200 OperationResult]
```

O cofre nasce travado; `PATCH /account/savings-lock` o destrava. O tier não é rebaixado após o saque.

## ATM e Street Payout

```mermaid
flowchart LR
    R((Rua)) -->|Street Payout: até 15.000 por vez| P[Pocket Cash: teto 20.000]
    P -->|Depósito no ATM| C[Checking: teto do tier]
    C -->|Saque no ATM| P
    C -->|Buck Yourself| S[Family Savings]
    S -->|Saque com cofre aberto| C
    C -->|BuckPix| O[Checking de outra conta]
```

Toda operação bloqueia a conta, verifica o saldo de origem e o teto do destino, e grava um lançamento. Street Payout é a exceção: não grava lançamento.

## Pendências

```mermaid
stateDiagram-v2
    [*] --> PENDING: BuckPix acima do teto, remetente já debitado
    PENDING --> CLAIMED: claim credita Checking e grava BUCKPIX_RECEIVED
    PENDING --> DECLINED: decline do destinatário devolve o valor
    PENDING --> CANCELLED: cancel do remetente devolve o valor
    CLAIMED --> [*]
    DECLINED --> [*]
    CANCELLED --> [*]
```

Novo `claim` em pendência resolvida devolve 409; novo `decline` devolve 204 sem efeito. O `claim` sem espaço devolve 422 e mantém a pendência aberta.

```mermaid
flowchart TD
    P[Pendência aberta] --> D{Quem age?}
    D -->|Destinatário aceita| E{Cabe no teto?}
    E -->|sim| C[Credita Checking: CLAIMED]
    E -->|não| X[422: libera espaço ou sobe de tier]
    X --> P
    D -->|Destinatário recusa| R[DECLINED]
    D -->|Remetente cancela| K[CANCELLED]
    R --> T{Cabe no teto do remetente?}
    K --> T
    T -->|sim| G[Credita e grava BUCKPIX_REFUNDED]
    T -->|não| F[Nova pendência REFUND para o remetente]
    F -->|aceita quando houver espaço| G
```

## Progressão de tier

```mermaid
stateDiagram-v2
    [*] --> STARTER
    STARTER --> HUSTLER: Savings de 10.000
    HUSTLER --> VICE_VIP: Savings de 50.000
    VICE_VIP --> PREMIUM_BLACK: Savings de 250.000
```

Um depósito grande pode pular tiers. Não há transição de volta.

## Cartão

```mermaid
flowchart TD
    I[Requisição em /card] --> A[Carrega conta e cartão]
    A --> Q{Operação}
    Q -->|GET| O[200 VirtualCard]
    Q -->|freeze| F[Altera frozen] --> O
    Q -->|rotate-cvv| V[Sorteia CVV] --> O
    Q -->|limit| T{Dentro do teto do tier?}
    T -->|não| X[422 CARD_LIMIT_EXCEEDS_TIER]
    T -->|sim| L[Altera limite] --> O
```

Fontes: `AuthService.java`, `BankingService.java`, `CardService.java`, `Account.java` e `PendingTransaction.java`.
