package com.ministore;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

final class ApiClient {
    static final String BASE_URL = System.getProperty("baseUrl", "http://localhost:3000");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    record Response(int status, JsonNode body) {}

    private ApiClient() {}

    static Response request(String method, String path, JsonNode body, String token) {
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(BASE_URL + path))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json");
            if (token != null && !token.isBlank()) {
                request.header("Authorization", "Bearer " + token);
            }
            if (body == null) {
                request.method(method, HttpRequest.BodyPublishers.noBody());
            } else {
                request.method(method, HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
            }
            HttpResponse<String> response = CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString());
            return new Response(response.statusCode(), JSON.readTree(response.body()));
        } catch (IOException e) {
            throw new IllegalStateException("Could not call " + method + " " + path, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted calling " + method + " " + path, e);
        }
    }

    static JsonNode json(String body) {
        try {
            return JSON.readTree(body);
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid JSON test data", e);
        }
    }

    static Response reset() {
        Response response = request("POST", "/api/reset", json("{}"), null);
        if (response.status() != 200) {
            throw new IllegalStateException("App reset failed: HTTP " + response.status());
        }
        return response;
    }

    static String login(String username, String password) {
        Response response = request("POST", "/api/login",
                json("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"), null);
        if (response.status() != 200) {
            throw new IllegalStateException("Could not sign in test user " + username + ": HTTP " + response.status());
        }
        return response.body().path("token").asText();
    }
}
