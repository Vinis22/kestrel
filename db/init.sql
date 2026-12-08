-- 1. CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS vector;

-- 2. Tabela semantic_cache: id BIGSERIAL PRIMARY KEY, use_case VARCHAR(50) NOT NULL, prompt_text TEXT NOT NULL, embedding vector(384) NOT NULL, response_text TEXT NOT NULL, model_used VARCHAR(120) NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
CREATE TABLE semantic_cache (
  id BIGSERIAL PRIMARY KEY,
  use_case VARCHAR(50) NOT NULL,
  prompt_text TEXT NOT NULL,
  embedding vector(384) NOT NULL,
  response_text TEXT NOT NULL,
  model_used VARCHAR(120) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 3. Indice HNSW em semantic_cache(embedding vector_cosine_ops).
CREATE INDEX IF NOT EXISTS idx_semantic_cache_embedding ON semantic_cache USING hnsw(embedding vector_cosine_ops);

-- 4. Tabela request_telemetry: id BIGSERIAL PRIMARY KEY, use_case VARCHAR(50) NOT NULL, prompt_preview VARCHAR(200) NOT NULL, route_type VARCHAR(30) NOT NULL, model_used VARCHAR(120) NOT NULL, latency_ms INTEGER NOT NULL, estimated_cost_usd NUMERIC(10,6) NOT NULL, cache_hit BOOLEAN NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
CREATE TABLE request_telemetry (
  id BIGSERIAL PRIMARY KEY,
  use_case VARCHAR(50) NOT NULL,
  prompt_preview VARCHAR(200) NOT NULL,
  route_type VARCHAR(30) NOT NULL,
  model_used VARCHAR(120) NOT NULL,
  latency_ms INTEGER NOT NULL,
  estimated_cost_usd NUMERIC(10,6) NOT NULL,
  cache_hit BOOLEAN NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);