package com.revision.ai;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeepSeekClientTest {

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private String startServer(int status, String responseBody,
                               AtomicReference<String> requestBody,
                               AtomicReference<String> authorization) throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8));
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        return "http://localhost:" + server.getAddress().getPort() + "/chat/completions";
    }

    @Test
    void streamChat_emitsTokensAndSendsExpectedRequest() throws Exception {
        String sse = "data: {\"choices\":[{\"delta\":{\"content\":\"截断误差\"}}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{\"content\":\"是指\"}}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{\"content\":\"【片段1】\"}}]}\n\n"
                + "data: [DONE]\n\n";
        AtomicReference<String> requestBody = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        String endpoint = startServer(200, sse, requestBody, authorization);

        DeepSeekClient client = new DeepSeekClient("test-key", endpoint, HttpClient.newHttpClient());
        List<String> tokens = new ArrayList<>();
        client.streamChat("系统提示", "用户问题", tokens::add);

        assertThat(tokens).containsExactly("截断误差", "是指", "【片段1】");
        assertThat(authorization.get()).isEqualTo("Bearer test-key");
        assertThat(requestBody.get())
                .contains("\"model\":\"deepseek-chat\"")
                .contains("\"temperature\":0.2")
                .contains("\"stream\":true")
                .contains("系统提示")
                .contains("用户问题");
    }

    @Test
    void streamChat_non200_throwsDeepSeekException() throws Exception {
        String endpoint = startServer(500, "server error",
                new AtomicReference<>(), new AtomicReference<>());
        DeepSeekClient client = new DeepSeekClient("test-key", endpoint, HttpClient.newHttpClient());

        assertThatThrownBy(() -> client.streamChat("s", "u", token -> {
        })).isInstanceOf(DeepSeekClient.DeepSeekException.class);
    }

    @Test
    void streamChat_blankKey_throwsDeepSeekException() {
        DeepSeekClient client = new DeepSeekClient("", "http://localhost:1/chat/completions",
                HttpClient.newHttpClient());

        assertThatThrownBy(() -> client.streamChat("s", "u", token -> {
        })).isInstanceOf(DeepSeekClient.DeepSeekException.class);
    }

    @Test
    void streamChat_ignoresNonDataLinesAndEmptyDelta() throws Exception {
        String sse = ": keep-alive\n\n"
                + "data: {\"choices\":[{\"delta\":{}}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{\"content\":\"答案\"}}]}\n\n"
                + "data: [DONE]\n\n";
        String endpoint = startServer(200, sse,
                new AtomicReference<>(), new AtomicReference<>());
        DeepSeekClient client = new DeepSeekClient("test-key", endpoint, HttpClient.newHttpClient());

        List<String> tokens = new ArrayList<>();
        client.streamChat("s", "u", tokens::add);

        assertThat(tokens).containsExactly("答案");
    }

}
