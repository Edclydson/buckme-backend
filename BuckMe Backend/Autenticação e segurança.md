---
tags: [buckme, backend, segurança]
---
# Autenticação e segurança

[[Início]] · [[API REST]] · [[Erros]]

A API não mantém sessão: cada requisição protegida leva `Authorization: Bearer <token>`. São públicos apenas `/api/auth/**` e `GET /api/health`.

## Fluxo da requisição

```mermaid
sequenceDiagram
    participant C as Cliente
    participant F as JwtAuthenticationFilter
    participant S as Spring Security
    participant A as Controller
    C->>F: Requisição com Bearer token
    F->>F: JwtService valida assinatura e validade
    alt token válido
        F->>S: BuckMePrincipal com ROLE_USER
        S->>A: Requisição autorizada
    else token ausente ou inválido
        F->>S: Contexto sem autenticação
        S-->>C: 401 em rota protegida
    end
```

## Cadastro

| Campo | Validação |
| --- | --- |
| `fullName` | 2 a 120 caracteres |
| `email` | E-mail válido, até 160 caracteres |
| `buckTag` | 3 a 32 caracteres: letras, números, ponto, `_` e `-` |
| `password` | 6 a 100 caracteres |

E-mail e BuckTag são gravados em minúsculas e são únicos. Em uma única transação, o cadastro cria usuário, conta, cartão virtual e o lançamento `WELCOME_BONUS`, e já devolve um token. Os saldos iniciais estão em [[Regras bancárias]].

## Login

`identifier` aceita e-mail ou BuckTag, com ou sem `@`. Usuário inexistente e senha errada produzem a mesma resposta, `INVALID_CREDENTIALS`.

## Token

- Assinatura HMAC com `JWT_SECRET`, que precisa ter pelo menos 32 bytes.
- `sub` contém o UUID do usuário; `email` e `buckTag` são claims adicionais.
- Validade padrão de 24 h, ajustável por `JWT_EXPIRATION_MS`.
- Não há refresh token nem revogação: um token vale até expirar.

## Demais controles

- Senhas são armazenadas com BCrypt.
- CSRF está desativado, pois a autenticação não usa cookies.
- CORS aceita as origens de `CORS_ALLOWED_ORIGINS` e os cabeçalhos `Authorization`, `Content-Type` e `Idempotency-Key`.

Fontes: `src/main/java/com/buckme/auth/`.
