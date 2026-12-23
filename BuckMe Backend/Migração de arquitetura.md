---
tags: [buckme, backend, arquitetura, migração]
status: proposta
---
# Migração de arquitetura

[[Início]] · [[Acoplamento entre módulos]] · [[Mapa de processos]] · [[Pontos de atenção]]

> [!info] Proposta
> Esta nota descreve um caminho sugerido, ainda não implementado nem aprovado.

## Qual arquitetura

| Termo | Significado | Papel aqui |
| --- | --- | --- |
| Monólito modular | Um deploy, com módulos de fronteiras explícitas | **Próximo passo recomendado** |
| Monólito distribuído | Vários deploys que precisam mudar e subir juntos | Resultado a evitar: custo da rede sem independência |
| Microsserviços | Deploys independentes, cada um com seus dados | Etapa posterior, se houver motivo |

O BuckMe hoje é um monólito em pacotes com ciclos. Separá-lo em serviços antes de quebrar os ciclos produziria um monólito distribuído.

## Módulos alvo

```mermaid
flowchart TD
    onboarding --> identity
    onboarding --> banking
    onboarding --> card
    card -->|consulta tier| banking
    banking -->|resolve BuckTag| identity
```

| Módulo | Origem | Responsabilidade |
| --- | --- | --- |
| `identity` | `auth`, `user` | Usuário, senha, token e BuckTag |
| `banking` | `account`, `transaction` | Saldos, tiers, lançamentos e pendências |
| `card` | `card` | Cartão virtual |
| `onboarding` | `AuthService.register` | Coordena o cadastro |

Conta e lançamentos ficam **juntos**: saldo e lançamento mudam na mesma transação. Separá-los trocaria uma transação local por uma saga, sem ganho.

## Etapas

### 0. Proteger o comportamento

- [x] Corrigir o 401 vazio e as falhas de idempotência e concorrência.
- [ ] Decidir os itens restantes de [[Pontos de atenção]].
- [ ] Criar testes HTTP de contrato com base em [[Payloads]].
- [ ] Automatizar os testes em PostgreSQL real, não só H2.

**Concluída quando** toda rota tiver teste de sucesso e de erro.

### 1. Monólito modular

- [ ] Extrair `BuckMePrincipal` e `BuckTag` para um módulo compartilhado.
- [ ] Criar `onboarding` e remover repositórios alheios de `AuthService`.
- [ ] Unir `account` e `transaction` em `banking`.
- [ ] Trocar entidades por IDs e interfaces entre módulos.
- [ ] Impedir novos ciclos com teste automático (Spring Modulith ou ArchUnit).

**Concluída quando** não houver ciclos e cada tabela for acessada só pelo módulo dono. O contrato HTTP não muda.

### 2. Preparar a separação

- [ ] Separar as tabelas em esquemas por módulo e remover FKs entre eles.
- [ ] Publicar eventos com outbox: `UserRegistered`, `TierUpgraded`, `TransferCompleted`.
- [ ] Assinar JWT com chave assimétrica. Com o HMAC atual, todo serviço que valida tokens também poderia emiti-los.
- [ ] Adicionar logs correlacionados, métricas e tracing.

**Concluída quando** um módulo puder ser removido do processo sem consulta SQL quebrada.

### 3. Extrair serviços, se necessário

Ordem sugerida:

1. **`card`** — menor risco: poucas rotas, não movimenta saldo e só precisa do tier.
2. **`identity`** — depende do JWT assimétrico e de `banking` ter cópia de nome e BuckTag.
3. **`banking`** — permanece como núcleo; não dividir.

Um gateway mantém as rotas `/api/**`, para que web e app não percebam a mudança.

## Quando extrair

Extraia um serviço apenas se houver necessidade concreta: escala muito diferente, equipes separadas, ciclo de deploy próprio ou isolamento de segurança. Se o objetivo for estudo, `card` basta para praticar gateway, eventos e observabilidade.

## O que muda ao distribuir

| Hoje | Distribuído |
| --- | --- |
| Cadastro grava tudo em uma transação | Conta e cartão criados por evento; o cliente pode ver um estado intermediário |
| Tier lido direto da conta | Chamada de rede ou cópia possivelmente desatualizada |
| Bônus de boas-vindas atômico | Consumidor idempotente, pois eventos podem repetir |
| Um serviço gratuito no Render | Vários serviços que suspendem, somando atrasos de inicialização |

## Decisões em aberto

- [ ] Motivo principal da migração: estudo, escala ou organização?
- [ ] O cadastro pode concluir antes de o cartão existir?
- [ ] Qual hospedagem e qual mensageria usar na etapa 3?
