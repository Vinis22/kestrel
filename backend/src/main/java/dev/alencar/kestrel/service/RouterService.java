package dev.alencar.kestrel.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;

@Service
public class RouterService {

    private final JdbcTemplate jdbcTemplate;
    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${OPENROUTER_API_KEY:}")
    private String openRouterKey;

    public RouterService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private String toVectorString(String prompt) {
        float[] vec = new float[384];
        String lower = (prompt == null ? "" : prompt).toLowerCase();
        for (int i = 0; i <= Math.max(0, lower.length() - 3); i++) {
            String gram = lower.substring(i, Math.min(lower.length(), i + 3));
            int idx = Math.abs(gram.hashCode()) % 384;
            vec[idx] += 1.0f;
        }
        double norm = 0.0;
        for (float v : vec) norm += v * v;
        norm = Math.sqrt(norm);
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < 384; i++) {
            if (i > 0) sb.append(",");
            sb.append(norm > 0 ? String.format(Locale.US, "%.5f", vec[i] / norm) : "0");
        }
        sb.append("]");
        return sb.toString();
    }

    public Map<String, Object> processPrompt(String useCase, String prompt) {
        long start = System.currentTimeMillis();
        String uc = (useCase == null || useCase.isBlank()) ? "chatbot" : useCase;
        String vecStr = toVectorString(prompt);

        List<Map<String, Object>> hits = jdbcTemplate.queryForList(
            "SELECT response_text, model_used, 1 - (embedding <=> ?::vector) AS sim FROM semantic_cache WHERE use_case = ? ORDER BY embedding <=> ?::vector LIMIT 1",
            vecStr, uc, vecStr
        );

        if (!hits.isEmpty()) {
            double sim = ((Number) hits.get(0).get("sim")).doubleValue();
            if (sim >= 0.94) {
                long lat = Math.max(1L, System.currentTimeMillis() - start);
                String resp = String.valueOf(hits.get(0).get("response_text"));
                String model = String.valueOf(hits.get(0).get("model_used"));
                logTelemetry(uc, prompt, "CACHE_HIT", model, (int) lat, 0.0, true);
                return Map.of("response", resp, "modelUsed", model, "routeType", "CACHE_HIT", "cacheHit", true, "latencyMs", lat, "estimatedCostUsd", 0.0);
            }
        }

        String model;
        double cost;
        switch (uc) {
            case "chatbot" -> { model = "deepseek/deepseek-chat"; cost = 0.00014; }
            case "ajuda_interna" -> { model = "qwen/qwen-2.5-72b-instruct"; cost = 0.00035; }
            case "processos" -> { model = "anthropic/claude-3.5-sonnet"; cost = 0.00300; }
            default -> { model = "ollama/local"; cost = 0.0; }
        }

        String answer = callProvider(model, prompt);
        long lat = Math.max(1L, System.currentTimeMillis() - start);

        jdbcTemplate.update(
            "INSERT INTO semantic_cache (use_case, prompt_text, embedding, response_text, model_used) VALUES (?, ?, ?::vector, ?, ?)",
            uc, prompt, vecStr, answer, model
        );
        logTelemetry(uc, prompt, "ROUTED", model, (int) lat, cost, false);
        return Map.of("response", answer, "modelUsed", model, "routeType", "ROUTED", "cacheHit", false, "latencyMs", lat, "estimatedCostUsd", cost);
    }

    private String callProvider(String model, String prompt) {
        if (openRouterKey != null && !openRouterKey.isBlank() && !"ollama/local".equals(model)) {
            try {
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.setBearerAuth(openRouterKey);
                Map<String, Object> body = Map.of("model", model, "messages", List.of(Map.of("role", "user", "content", prompt)));
                ResponseEntity<Map> res = restTemplate.postForEntity("https://openrouter.ai/api/v1/chat/completions", new HttpEntity<>(body, headers), Map.class);
                List choices = (List) res.getBody().get("choices");
                Map msg = (Map) ((Map) choices.get(0)).get("message");
                return String.valueOf(msg.get("content"));
            } catch (Exception ignored) {}
        }
        return "[FinOps Demo | " + model + "] Resposta roteada com sucesso para: " + prompt;
    }

    private void logTelemetry(String uc, String prompt, String routeType, String model, int lat, double cost, boolean hit) {
        String preview = prompt.length() > 180 ? prompt.substring(0, 180) : prompt;
        jdbcTemplate.update(
            "INSERT INTO request_telemetry (use_case, prompt_preview, route_type, model_used, latency_ms, estimated_cost_usd, cache_hit) VALUES (?, ?, ?, ?, ?, ?, ?)",
            uc, preview, routeType, model, lat, cost, hit
        );
    }

    public Map<String, Object> getMetrics() {
        Map<String, Object> agg = jdbcTemplate.queryForMap(
            "SELECT COUNT(*) AS total, COALESCE(SUM(CASE WHEN cache_hit THEN 1 ELSE 0 END),0) AS hits, COALESCE(AVG(latency_ms),0) AS avg_lat FROM request_telemetry"
        );
        long total = ((Number) agg.get("total")).longValue();
        long hits = ((Number) agg.get("hits")).longValue();
        double hitRate = total > 0 ? (hits * 100.0) / total : 0.0;
        double saved = hits * 0.003;
        List<Map<String, Object>> recent = jdbcTemplate.queryForList("SELECT * FROM request_telemetry ORDER BY id DESC LIMIT 20");
        return Map.of("totalRequests", total, "cacheHits", hits, "cacheHitRate", Math.round(hitRate * 10.0) / 10.0, "avgLatencyMs", Math.round(((Number) agg.get("avg_lat")).doubleValue()), "totalSavedUsd", Math.round(saved * 10000.0) / 10000.0, "recentRequests", recent);
    }
}
