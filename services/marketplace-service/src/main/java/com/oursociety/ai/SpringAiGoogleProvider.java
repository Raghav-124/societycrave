package com.oursociety.ai;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Uses Spring AI's Google GenAI ChatModel; API keys remain in configuration and never enter prompts or logs. */
@Component
@ConditionalOnProperty(prefix = "app.ai", name = "enabled", havingValue = "true")
public class SpringAiGoogleProvider implements AiModelProvider {
    private final ChatClient client;

    public SpringAiGoogleProvider(ChatClient.Builder builder) {
        this.client = builder.build();
    }

    @Override
    public <T> T structured(String systemPrompt, String userPrompt, Class<T> responseType) {
        String rendered = new PromptTemplate("{request}").render(Map.of("request", userPrompt));
        return client.prompt().system(systemPrompt).user(rendered).call().entity(responseType);
    }

    @Override
    public String text(String systemPrompt, String userPrompt, Object... requestTools) {
        String rendered = new PromptTemplate("{request}").render(Map.of("request", userPrompt));
        var request = client.prompt().system(systemPrompt).user(rendered);
        if (requestTools != null && requestTools.length > 0) request.tools(requestTools);
        return request.call().content();
    }
}
