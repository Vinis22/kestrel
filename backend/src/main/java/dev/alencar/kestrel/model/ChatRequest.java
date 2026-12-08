package dev.alencar.kestrel.model;

public record ChatRequest(String useCase, String prompt) {
    public String getUseCase() { return useCase; }
    public String getPrompt() { return prompt; }
}
