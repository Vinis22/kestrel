<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'

interface RequestLog {
  id: number
  use_case: string
  prompt_preview: string
  route_type: string
  model_used: string
  latency_ms: number
  estimated_cost_usd: number
  cache_hit: boolean
  created_at: string
}

interface Metrics {
  totalRequests: number
  cacheHitRate: number
  avgLatencyMs: number
  totalSavedUsd: number
  recentRequests: RequestLog[]
}

const models = [
  { id: 'deepseek-v3', label: 'DeepSeek V3', cost: '$0.27 / 1M tokens' },
  { id: 'qwen-2.5-72b', label: 'Qwen 2.5 72B', cost: '$0.35 / 1M tokens' },
  { id: 'claude-3.5-sonnet', label: 'Claude 3.5 Sonnet', cost: '$3.00 / 1M tokens' },
  { id: 'ollama-local', label: 'Ollama Local', cost: 'Grátis (Local)' },
]

const selectedModel = ref(models[0].id)
const promptText = ref('Explique em 2 frases como funciona o isolamento MVCC no PostgreSQL.')
const loading = ref(false)
const errorMsg = ref('')
const lastRoute = ref<'IDLE' | 'HIT' | 'MISS'>('IDLE')
const latestResponse = ref('')

const metrics = ref<Metrics>({
  totalRequests: 0,
  cacheHitRate: 0,
  avgLatencyMs: 0,
  totalSavedUsd: 0,
  recentRequests: [],
})

const hitPercent = computed(() => Math.min(100, Math.max(0, metrics.value.cacheHitRate)).toFixed(1))

async function fetchMetrics() {
  try {
    const res = await fetch('/api/v1/metrics')
    if (!res.ok) return
    const data = await res.json()
    metrics.value = {
      totalRequests: data.totalRequests ?? 0,
      cacheHitRate: data.cacheHitRate ?? 0,
      avgLatencyMs: data.avgLatencyMs ?? 0,
      totalSavedUsd: data.totalSavedUsd ?? 0,
      recentRequests: Array.isArray(data.recentRequests) ? data.recentRequests : [],
    }
  } catch {
    // Keep last known metrics
  }
}

async function runPrompt() {
  if (!promptText.value.trim() || loading.value) return
  loading.value = true
  errorMsg.value = ''
  try {
    const res = await fetch('/api/v1/route', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ model: selectedModel.value, prompt: promptText.value }),
    })
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    const data = await res.json()
    lastRoute.value = data.cacheHit ? 'HIT' : 'MISS'
    latestResponse.value = data.response ?? data.answer ?? JSON.stringify(data)
    await fetchMetrics()
  } catch (err: unknown) {
    errorMsg.value = err instanceof Error ? err.message : 'Falha na requisição'
  } finally {
    loading.value = false
  }
}

onMounted(fetchMetrics)
</script>

<template>
  <div class="editorial-page">
    <header class="masthead">
      <div>
        <span class="kicker">ROTEADOR FINOPS &amp; CACHE SEMÂNTICO PARA LLMs</span>
        <h1 class="serif-title">Kestrel</h1>
        <p class="hero-desc">
          Em vez de pagar por perguntas repetidas ou parecidas na API da OpenAI/Anthropic, o Kestrel
          consulta o <strong>pgvector</strong> antes. Se já existir resposta parecida (&ge; 94%), ele
          responde em ~12ms a <strong>custo zero</strong>.
        </p>
      </div>
      <div class="savings-hero">
        <div class="savings-label">ECONOMIA ACUMULADA</div>
        <div class="savings-val">${{ metrics.totalSavedUsd.toFixed(4) }}</div>
        <div class="savings-sub">{{ hitPercent }}% de acerto no cache &middot; {{ metrics.avgLatencyMs.toFixed(0) }}ms média</div>
      </div>
    </header>

    <main class="sheet">
      <section class="guide-banner">
        <strong>Como testar em 10 segundos:</strong>
        <span>1. Clique em <em>Enviar Pergunta</em> com o texto já preenchido (1ª vez vai para o LLM).</span>
        <span>2. Clique novamente na mesma pergunta (ou mude poucas palavras) e veja o <strong>CACHE HIT ($0)</strong> acontecer.</span>
      </section>

      <section class="bento-two">
        <div class="card">
          <div class="card-head">
            <h2>1. Faça uma pergunta</h2>
            <span class="mono-meta">Escolha o modelo de fallback</span>
          </div>
          <div class="model-tabs">
            <button
              v-for="m in models"
              :key="m.id"
              type="button"
              class="model-tab"
              :class="{ active: selectedModel === m.id }"
              @click="selectedModel = m.id"
            >
              <span>{{ m.label }}</span>
              <span class="tab-cost">{{ m.cost }}</span>
            </button>
          </div>
          <textarea
            v-model="promptText"
            rows="3"
            class="editor"
            placeholder="Digite uma pergunta..."
          ></textarea>
          <div class="card-foot">
            <span v-if="errorMsg" class="err-msg">{{ errorMsg }}</span>
            <button type="button" class="btn-ink" :disabled="loading" @click="runPrompt">
              {{ loading ? 'Roteando...' : 'Enviar Pergunta' }}
            </button>
          </div>
        </div>

        <div class="card">
          <div class="card-head">
            <h2>2. Decisão do Roteador</h2>
            <span class="mono-meta">
              {{ lastRoute === 'HIT' ? 'CACHE HIT (Economia 100%)' : lastRoute === 'MISS' ? 'CACHE MISS (Chamou LLM)' : 'Aguardando envio' }}
            </span>
          </div>
          <div class="output-well">
            <pre v-if="latestResponse" class="well-pre">{{ latestResponse }}</pre>
            <p v-else class="well-empty">
              A resposta aparecerá aqui. Na 1ª execução ela é salva no PostgreSQL (pgvector); na 2ª, volta direto do cache sem custo.
            </p>
          </div>
        </div>
      </section>

      <section class="card">
        <div class="card-head">
          <h2>Histórico de Roteamento</h2>
          <span class="mono-meta">{{ metrics.recentRequests.length }} registros</span>
        </div>
        <div class="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Modelo</th>
                <th>Pergunta</th>
                <th class="num">Latência</th>
                <th class="num">Resultado</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="metrics.recentRequests.length === 0">
                <td colspan="4" class="empty-row">Nenhuma pergunta enviada ainda. Use o botão "Enviar Pergunta" acima.</td>
              </tr>
              <tr v-for="row in metrics.recentRequests" :key="row.id">
                <td class="mono">{{ row.model_used }}</td>
                <td class="truncate">{{ row.prompt_preview }}</td>
                <td class="num mono">{{ row.latency_ms }} ms</td>
                <td class="num">
                  <span class="pastel-tag" :class="row.cache_hit ? 'tag-green' : 'tag-amber'">
                    {{ row.cache_hit ? 'CACHE HIT ($0)' : row.route_type }}
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </main>
  </div>
</template>

<style scoped>
.editorial-page {
  min-height: 100vh;
  background: #f7f6f3;
  color: #111111;
  font-family: 'SF Pro Display', 'Helvetica Neue', -apple-system, sans-serif;
}
.masthead {
  max-width: 1160px;
  margin: 0 auto;
  padding: 28px 32px 22px;
  border-bottom: 1px solid #e5e4df;
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
}
.kicker {
  display: block;
  font-size: 11px;
  letter-spacing: 0.1em;
  color: #787774;
  margin-bottom: 4px;
}
.serif-title {
  margin: 0 0 8px;
  font-family: 'Newsreader', 'Georgia', serif;
  font-size: 36px;
  font-weight: 500;
  letter-spacing: -0.03em;
  line-height: 1;
}
.hero-desc {
  margin: 0;
  font-size: 14px;
  color: #4b4a47;
  max-width: 600px;
  line-height: 1.5;
}
.savings-hero {
  background: #ffffff;
  border: 1px solid #e5e4df;
  border-radius: 6px;
  padding: 14px 20px;
  text-align: right;
  min-width: 220px;
}
.savings-label {
  font-size: 10px;
  letter-spacing: 0.08em;
  color: #787774;
}
.savings-val {
  font-size: 28px;
  font-weight: 700;
  color: #346538;
  margin: 4px 0;
}
.savings-sub {
  font-size: 12px;
  color: #787774;
}
.sheet {
  max-width: 1160px;
  margin: 0 auto;
  padding: 22px 32px 48px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}
.guide-banner {
  background: #edf3ec;
  border: 1px solid #cde3ce;
  border-radius: 6px;
  padding: 12px 18px;
  font-size: 13px;
  color: #1f3d22;
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  align-items: center;
}
.bento-two {
  display: grid;
  grid-template-columns: 1.15fr 0.85fr;
  gap: 20px;
}
.card {
  background: #ffffff;
  border: 1px solid #eaeaea;
  border-radius: 6px;
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.card-head h2 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}
.mono-meta {
  font-family: 'Geist Mono', monospace;
  font-size: 12px;
  color: #787774;
}
.model-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.model-tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 10px;
  border-radius: 4px;
  background: #f7f6f3;
  border: 1px solid #e5e4df;
  color: #2f3437;
  font-size: 12px;
  cursor: pointer;
}
.model-tab.active {
  background: #111111;
  border-color: #111111;
  color: #ffffff;
}
.tab-cost {
  opacity: 0.7;
  font-size: 11px;
}
.editor {
  width: 100%;
  box-sizing: border-box;
  background: #fbfbfa;
  border: 1px solid #e5e4df;
  border-radius: 4px;
  padding: 10px 12px;
  color: #111111;
  font-family: inherit;
  font-size: 13px;
}
.card-foot {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
}
.err-msg {
  font-size: 12px;
  color: #9f2f2d;
}
.btn-ink {
  padding: 9px 18px;
  border-radius: 4px;
  border: none;
  background: #111111;
  color: #ffffff;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
}
.output-well {
  background: #fbfbfa;
  border: 1px solid #eaeaea;
  border-radius: 4px;
  padding: 14px;
  flex: 1;
}
.well-pre {
  margin: 0;
  font-size: 12px;
  white-space: pre-wrap;
}
.well-empty {
  margin: 0;
  font-size: 13px;
  color: #787774;
  line-height: 1.5;
}
.table-wrap {
  overflow-x: auto;
}
table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
th {
  text-align: left;
  padding: 10px 12px;
  color: #787774;
  border-bottom: 1px solid #eaeaea;
}
td {
  padding: 11px 12px;
  border-bottom: 1px solid #f2f1ed;
}
.num {
  text-align: right;
}
.mono {
  font-family: 'Geist Mono', monospace;
}
.truncate {
  max-width: 340px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.empty-row {
  text-align: center;
  color: #787774;
  padding: 24px;
}
.pastel-tag {
  display: inline-block;
  padding: 3px 8px;
  border-radius: 4px;
  font-size: 11px;
  font-weight: 500;
}
.tag-green {
  background: #edf3ec;
  color: #346538;
}
.tag-amber {
  background: #fbf3db;
  color: #956400;
}
@media (max-width: 900px) {
  .masthead,
  .bento-two {
    grid-template-columns: 1fr;
    flex-direction: column;
    align-items: stretch;
  }
}
</style>
