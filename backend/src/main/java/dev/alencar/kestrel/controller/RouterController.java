package dev.alencar.kestrel.controller;

import dev.alencar.kestrel.model.ChatRequest;
import dev.alencar.kestrel.service.RouterService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class RouterController {

    private final RouterService routerService;

    @Autowired
    public RouterController(RouterService routerService) {
        this.routerService = routerService;
    }

    @PostMapping("/chat")
    public ResponseEntity<Map<String, Object>> chat(@RequestBody ChatRequest request) {
        return ResponseEntity.ok(routerService.processPrompt(request.getUseCase(), request.getPrompt()));
    }

    @GetMapping("/metrics")
    public ResponseEntity<Map<String, Object>> getMetrics() {
        Map<String, Object> metrics = routerService.getMetrics();
        if (metrics == null) {
            return ResponseEntity.notFound().build();
        } else {
            return ResponseEntity.ok(metrics);
        }
    }
}