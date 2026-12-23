---
tags: [buckme, backend, pendências-técnicas]
---
# Pontos de atenção

[[Início]] · [[Regras bancárias]] · [[API REST]]

Situação em 23/12/2026, após a rodada de correções. Remova cada item quando for resolvido.

## Decisões tomadas

- **Cartão congelado** deve bloquear qualquer pagamento feito com o cartão. Como nenhuma operação usa o cartão hoje, a regra fica adiada até existir uma.
- **Pendências** nascem de BuckPix que não cabe no teto do destinatário. Implementado; veja [[Regras bancárias]].
- **Estorno sem espaço** fica pendente para o remetente até ele liberar espaço ou subir de tier.
- **Pendência não expira**, mas o remetente pode cancelá-la enquanto estiver aberta.
- **Street Payout** não aparece no extrato: representa dinheiro físico recebido em mãos e ainda não depositado.

## Riscos técnicos

- [ ] **Dados do cartão expostos.** `GET /api/card` devolve número completo e CVV, guardados em texto puro. Aceitável apenas por ser um simulador.
- [ ] **Saldos sem `CHECK` no banco.** As regras de saldo dependem só do código.
- [ ] **Street Payout sem idempotência.** A rota não aceita `Idempotency-Key`, então repetir a requisição soma o valor de novo.
- [ ] **Clientes ainda não acompanham as pendências.** Web e app mostram o envio pendente como concluído, não listam nem cancelam envios pendentes e oferecem recusar um estorno, o que devolve 409. O tipo `BUCKPIX_REFUNDED` aparece com ícone ou texto genérico.
- [ ] **Chave longa é truncada.** Chaves com os mesmos 80 primeiros caracteres são tratadas como iguais.

Fontes: `BankingService.java`, `CardService.java`, `AuthDtos.java`, `GlobalExceptionHandler.java` e `src/main/resources/db/migration/`.
