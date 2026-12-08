# Kestrel — FinOps LLM Router & Semantic Cache

![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)
![Stack](https://img.shields.io/badge/Stack-Java%20%7C%20Spring%20Boot%20%7C%20PostgreSQL%20pgvector%20%7C%20Vue%203-0f172a)

**Kestrel** é um roteador inteligente de LLMs com **Cache Semântico** baseado em **PostgreSQL (`pgvector` + índice HNSW)**. Ele intercepta prompts equivalentes ou semanticamente próximos (similaridade de cosseno ≥ 0.94) e responde em ~12ms a custo zero de tokens, reduzindo drasticamente gastos com APIs de IA em produção.

---

## Principais Funcionalidades

- **Semantic Cache (`pgvector` HNSW):** Busca vetorial de alta performance para reutilizar respostas já validadas sem acionar o provedor de LLM.
- **FinOps Routing:** Roteamento dinâmico por complexidade e orçamento, exibindo economia real em USD e redução de latência.
- **Painel Interativo (Vue 3 + TypeScript):** Visualização clara de Cache Hits vs. Misses, score de similaridade e telemetria de economia.
- **Stack 100% Dockerizada:** Pronto para subir localmente com um único comando.

---

## Arquitetura

```text
Client / UI (Vue 3)
       │
       ▼
Spring Boot Router ──► Embedding & Cosine Search ──► PostgreSQL (pgvector / HNSW)
       │                                               │
       ├─ Cache HIT (≥ 0.94) ◄─────────────────────────┘ (~12ms, $0.00)
       │
       └─ Cache MISS ──► LLM Provider ──► Persist Vector + Response
```

---

## Como Executar

```bash
git clone https://github.com/Vinis22/kestrel.git
cd kestrel
docker compose up --build
```

Após subir os containers, acesse o painel web na porta configurada no `docker-compose.yml`.

---

## Licença

Distribuído sob a licença **MIT**. Veja [LICENSE](LICENSE) para mais informações.
