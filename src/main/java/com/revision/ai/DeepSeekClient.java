package com.revision.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.revision.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

@Slf4j
@Component
public class DeepSeekClient {

    static final String DEFAULT_ENDPOINT = "https://api.deepseek.com/chat/completions";

    private final String apiKey;
    private final String endpoint;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    @Autowired
    public DeepSeekClient(AppProperties appProperties) {
        this(appProperties.getDeepseekKey(), DEFAULT_ENDPOINT,
                HttpClient.newHttpClient(), new ObjectMapper());
    }

    DeepSeekClient(String apiKey, String endpoint, HttpClient httpClient) {
        this(apiKey, endpoint, httpClient, new ObjectMapper());
    }

    DeepSeekClient(String apiKey, String endpoint, HttpClient httpClient, ObjectMapper objectMapper) {
        this.apiKey = apiKey;
        this.endpoint = endpoint;
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
    }

    public void streamChat(String systemPrompt, String userPrompt, Consumer<String> onToken) {
        log.info("deepseek streamChat start endpoint={}", endpoint);
        if (apiKey == null || apiKey.isBlank()) {
            throw new DeepSeekException("DeepSeek API key 未配置");
        }
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", "deepseek-chat");
        body.put("temperature", 0.2);
        body.put("stream", true);
        ArrayNode messages = body.putArray("messages");
        messages.addObject().put("role", "system").put("content", systemPrompt);
        messages.addObject().put("role", "user").put("content", userPrompt);

        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();

        try {
            HttpResponse<InputStream> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream bodyStream = response.body()) {
                if (response.statusCode() != 200) {
                    log.error("deepseek non-200 status={}", response.statusCode());
                    throw new DeepSeekException("DeepSeek 返回状态码 " + response.statusCode());
                }
                readStream(bodyStream, onToken);
            }
        } catch (IOException e) {
            throw new DeepSeekException("DeepSeek 网络异常", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DeepSeekException("DeepSeek 调用被中断", e);
        }
    }

    private void readStream(InputStream stream, Consumer<String> onToken) throws IOException {
        try (BufferedReader reader =
                     new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring(5).trim();
                if (data.isEmpty() || "[DONE]".equals(data)) {
                    continue;
                }
                JsonNode content = objectMapper.readTree(data)
                        .path("choices").path(0).path("delta").path("content");
                if (content.isTextual() && !content.asText().isEmpty()) {
                    onToken.accept(content.asText());
                }
            }
        }
    }

    public static class DeepSeekException extends RuntimeException {

        public DeepSeekException(String message) {
            super(message);
        }

        public DeepSeekException(String message, Throwable cause) {
            super(message, cause);
        }

    }

}
