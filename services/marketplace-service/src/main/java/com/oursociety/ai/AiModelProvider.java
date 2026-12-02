package com.oursociety.ai;

/** Isolates Spring AI calls so the application can use deterministic fallbacks when no model is enabled. */
public interface AiModelProvider {
    <T> T structured(String systemPrompt, String userPrompt, Class<T> responseType);

    String text(String systemPrompt, String userPrompt, Object... requestTools);
}
