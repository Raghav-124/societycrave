package com.oursociety.ai;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Opt-in real-provider smoke test; ordinary suite execution never consumes Gemini quota. */
@EnabledIfEnvironmentVariable(named = "GEMINI_SMOKE_TEST", matches = "true")
@SpringBootTest(classes = GeminiSpringAiSmokeTest.SmokeApplication.class, properties = {
    "app.ai.enabled=true",
    "spring.ai.model.chat=google-genai",
    "spring.ai.google.genai.api-key=${GEMINI_API_KEY}",
    "spring.ai.google.genai.chat.options.model=${GEMINI_MODEL:gemini-3.1-flash-lite}",
    "spring.ai.google.genai.chat.options.max-output-tokens=24"
})
class GeminiSpringAiSmokeTest {
    @Autowired AiModelProvider provider;

    @Test
    void generatesAResponseThroughSpringAiAndTheConfiguredGoogleModel() {
        String response;
        try {
            response = provider.text("Return concise plain text.", "Reply with exactly the word OK.");
        } catch (RuntimeException failure) {
            StringBuilder causes = new StringBuilder();
            Throwable cause = failure;
            for (int depth = 0; cause != null && depth < 6; depth++, cause = cause.getCause()) {
                if (!causes.isEmpty()) causes.append(" -> ");
                causes.append(cause.getClass().getSimpleName());
            }
            org.junit.jupiter.api.Assertions.fail("Spring AI smoke request failed (" + causes + ")");
            return;
        }
        assertTrue(response != null && response.toUpperCase().contains("OK"),
            "Configured Spring AI model should return the requested smoke-test marker");
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration(exclude = { DataSourceAutoConfiguration.class, HibernateJpaAutoConfiguration.class })
    @Import({ AiConfiguration.class, SpringAiGoogleProvider.class })
    static class SmokeApplication {}
}
