package com.example.campussecondhand.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.orders.expiration-enabled=false",
    "spring.profiles.active=cloud",
    "spring.datasource.url=jdbc:h2:mem:deployment_flow;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa", "spring.datasource.password=",
    "jwt.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA==",
    "spring.sql.init.mode=always", "spring.sql.init.schema-locations=file:../../deployment/schema.sql",
    "app.frontend-base-url=https://demo.example", "app.cors.allowed-origins=https://frontend.example",
    "spring.mail.username=test@example.invalid", "spring.mail.password=test-only"
})
class DeploymentFlowTest {
    @Autowired TestRestTemplate http;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @LocalServerPort int port;

    @Test void registrationLoginPublishBrowseAndReadBack() throws Exception {
        String username = "demo" + UUID.randomUUID().toString().substring(0, 8);
        String password = "Test-only-123!";
        JsonNode registered = post("/api/auth/register", Map.of("username", username,
                "email", username + "@example.invalid", "password", password, "confirmPassword", password), null);
        assertEquals(200, registered.path("code").asInt());
        assertFalse(registered.path("data").has("password"));
        JsonNode login = post("/api/auth/login", Map.of("username", username, "password", password), null);
        assertEquals(200, login.path("code").asInt());
        String token = login.path("data").path("token").asText();
        assertFalse(token.isBlank());
        JsonNode created = post("/api/products/create", Map.of("title", "Deployment test book",
                "description", "Isolated integration test", "price", 12.50, "category", "books",
                "condition", "九成新", "images", "[]"), token);
        assertEquals(200, created.path("code").asInt(), created.toString());
        long id = created.path("data").path("id").asLong();
        JsonNode list = mapper.readTree(http.getForObject("/api/products/list", String.class));
        assertEquals(200, list.path("code").asInt());
        assertTrue(list.path("data").toString().contains("Deployment test book"));
        assertEquals(0, new BigDecimal("12.50").compareTo(jdbc.queryForObject(
                "SELECT price FROM products WHERE id = ?", BigDecimal.class, id)));
        assertTrue(jdbc.queryForObject("SELECT password FROM users WHERE username = ?", String.class, username).startsWith("$2"));
        assertEquals(200, http.getForEntity("/api/health", String.class).getStatusCode().value());
        JsonNode unauthorized = post("/api/products/create", Map.of("title", "Blocked", "price", 1), null);
        assertEquals(401, unauthorized.path("code").asInt());
        assertEquals(404, http.getForEntity("/api/unknown", String.class).getStatusCode().value());
    }

    @Test void restrictsCrossOriginRequestsToConfiguredFrontend() throws Exception {
        // HttpURLConnection suppresses Origin; the JDK HTTP client sends the actual browser preflight headers.
        var client = java.net.http.HttpClient.newHttpClient();
        var uri = java.net.URI.create("http://localhost:" + port + "/api/products/create");
        var allowed = client.send(java.net.http.HttpRequest.newBuilder(uri)
                .header("Origin", "https://frontend.example")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "authorization, content-type")
                .method("OPTIONS", java.net.http.HttpRequest.BodyPublishers.noBody()).build(),
                java.net.http.HttpResponse.BodyHandlers.ofString());
        assertEquals(200, allowed.statusCode());
        assertEquals("https://frontend.example", allowed.headers().firstValue("Access-Control-Allow-Origin").orElse(null));
        var denied = client.send(java.net.http.HttpRequest.newBuilder(uri)
                .header("Origin", "https://untrusted.example")
                .header("Access-Control-Request-Method", "POST")
                .method("OPTIONS", java.net.http.HttpRequest.BodyPublishers.noBody()).build(),
                java.net.http.HttpResponse.BodyHandlers.ofString());
        assertEquals(403, denied.statusCode());
    }

    @Test void realHttpMessagingUsesAuthenticatedSenderAndHidesPrivateContactData() throws Exception {
        String suffix=UUID.randomUUID().toString().substring(0,8);
        String sender="sender"+suffix, receiver="receiver"+suffix, password="Test-only-password";
        JsonNode senderUser=post("/api/auth/register",Map.of("username",sender,"email",sender+"@example.invalid","password",password,"confirmPassword",password),null);
        JsonNode receiverUser=post("/api/auth/register",Map.of("username",receiver,"email",receiver+"@example.invalid","password",password,"confirmPassword",password),null);
        String token=post("/api/auth/login",Map.of("username",sender,"password",password),null).path("data").path("token").asText();
        long receiverId=receiverUser.path("data").path("id").asLong();
        JsonNode sent=post("/api/messages/send",Map.of("receiverId",receiverId,"senderId",receiverId,"content","Hello from isolated HTTP test"),token);
        assertEquals(200,sent.path("code").asInt());
        assertEquals(senderUser.path("data").path("id").asLong(),sent.path("data").path("senderId").asLong());
        HttpHeaders headers=new HttpHeaders();headers.setBearerAuth(token);
        String body=http.exchange("/api/messages/sent",HttpMethod.GET,new HttpEntity<>(headers),String.class).getBody();
        JsonNode contact=mapper.readTree(body).path("data").get(0).path("receiver");
        assertEquals(receiver,contact.path("username").asText());
        assertTrue(contact.path("email").isNull()||contact.path("email").isMissingNode());
        assertTrue(contact.path("phone").isNull()||contact.path("phone").isMissingNode());
        assertFalse(contact.has("password"));
    }

    @Test void reportPagesSupportDirectNavigationWithoutSwallowingUnknownApiRoutes() {
        assertEquals(200,http.getForEntity("/reports",String.class).getStatusCode().value());
        assertEquals(200,http.getForEntity("/admin/reports",String.class).getStatusCode().value());
        assertEquals(404,http.getForEntity("/api/unknown",String.class).getStatusCode().value());
    }

    private JsonNode post(String path, Map<String, ?> body, String token) throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) headers.setBearerAuth(token);
        return mapper.readTree(http.postForObject(path, new HttpEntity<>(body, headers), String.class));
    }
}
