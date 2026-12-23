---
tags: [buckme, backend]
---
# BuckMe Backend

API REST do simulador bancário BuckMe, em Java 17, Spring Boot 4 e PostgreSQL. O serviço controla identidade, saldos, transferências, poupança, dinheiro no bolso, pendências e cartão virtual.

## Começar

- [[Desenvolvimento local]] — ambiente, variáveis, testes e diagnóstico.
- [[Deploy]] — Render, Neon e perfil `prod`.

## Entender

- [[Arquitetura e dados]] — pacotes, fluxo de requisição e esquema.
- [[Autenticação e segurança]] — cadastro, login, JWT e CORS.
- [[Fluxos]] — diagramas de cada operação.
- [[Mapa de processos]] — leituras, gravações, bloqueios e invariantes.
- [[Regras bancárias]] — tiers, limites, lançamentos, pendências e idempotência.

## Consultar

- [[API REST]] — operações HTTP, entradas e respostas.
- [[Payloads]] — requests e responses reais de cada rota.
- [[Erros]] — formato e códigos de erro.
- [[Pontos de atenção]] — limitações conhecidas do código.

## Evoluir

- [[Acoplamento entre módulos]] — dependências, ciclos e donos das tabelas.
- [[Migração de arquitetura]] — proposta em etapas até serviços separados.

[Documentação do frontend](obsidian://open?vault=BuckMe%20Frontend&file=In%C3%ADcio)

Os caminhos de código destas notas são relativos à raiz do repositório `backend/`.
