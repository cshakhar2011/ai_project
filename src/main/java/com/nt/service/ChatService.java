package com.nt.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.*;

@Service
public class ChatService {

    private final WebClient webClient;

    @Value("${spring.ai.openai.api-key}")
    private String apiKey;

    // Constructor
    public ChatService() {
        this.webClient = WebClient.builder().baseUrl("https://api.openai.com/v1").build();
    }

    public String getChatResponse(String userMessage) {

        // 🔹 Request Body
        Map<String, Object> request = new HashMap<>();
        request.put("model", "gpt-4o-mini");
        request.put("max_tokens", 100);

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "user", "content", userMessage));

        request.put("messages", messages);

        try {
            Map<String, Object> response = webClient.post().uri("/chat/completions").header("Authorization", "Bearer " + apiKey).header("Content-Type", "application/json").bodyValue(request).retrieve().bodyToMono(Map.class)
                    // 🔥 Retry if rate limited
                    .retryWhen(Retry.backoff(3, Duration.ofSeconds(2)).onRetryExhaustedThrow((spec, signal) -> new RuntimeException("❌ API limit reached or billing issue")))
                    .block();
            return extractContent(response);

        } catch (WebClientResponseException e) {

            if (e.getStatusCode().value() == 429) {
                return "⚠️ Too many requests. Please wait and try again.";
            } else if (e.getStatusCode().value() == 401) {
                return "❌ Invalid API key. Check your key.";
            } else if (e.getStatusCode().value() == 403) {
                return "❌ Access denied. Check billing/quota.";
            }

            return "Error: " + e.getResponseBodyAsString();

        } catch (Exception e) {
            return "Unexpected Error: " + e.getMessage();
        }
    }

    // 🔹 Extract AI response safely
    private String extractContent(Map<String, Object> response) {

        if (response == null) {
            return "❌ No response from AI";
        }

        List<Map<String, Object>> choices = (List<Map<String, Object>>) response.get("choices");

        if (choices == null || choices.isEmpty()) {
            return "❌ No choices returned";
        }

        Map<String, Object> choice = choices.get(0);
        Map<String, Object> message = (Map<String, Object>) choice.get("message");

        if (message == null) {
            return "❌ No message in response";
        }

        return message.get("content").toString();
    }
}