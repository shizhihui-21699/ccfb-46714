package com.forestfarm.timber.web;

import com.forestfarm.timber.config.ConfigLoader;
import com.forestfarm.timber.config.Json;
import com.forestfarm.timber.manifest.ManifestSheet;
import com.forestfarm.timber.model.TruckManifest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScaleHttpServerTest {

    private static ScaleHttpServer server;
    private static HttpClient http;
    private static String base;

    @BeforeAll
    static void startServer() throws Exception {
        ConfigLoader.AppConfig config = ConfigLoader.load(null);
        server = new ScaleHttpServer(config).start("127.0.0.1", 0);
        base = "http://127.0.0.1:" + server.port();
        http = HttpClient.newHttpClient();
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop();
        }
    }

    @Test
    void healthOk() throws Exception {
        HttpResponse<String> resp = http.send(
                HttpRequest.newBuilder(URI.create(base + "/health")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, resp.statusCode());
        assertTrue(resp.body().contains("timber-scaling"));
    }

    @Test
    void volumeEndpoint() throws Exception {
        HttpResponse<String> resp = http.send(
                HttpRequest.newBuilder(URI.create(base + "/api/volume?d=20&l=4")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, resp.statusCode());
        assertTrue(resp.body().contains("0.16"), resp.body());
        assertTrue(resp.body().contains("LARGE"));
    }

    @Test
    void scaleLogEndpoint() throws Exception {
        String body = """
                {"logId":"H1","speciesCode":"SHANMU","shortDiameterCm":13.5,"lengthM":2.4}
                """;
        HttpResponse<String> resp = http.send(
                HttpRequest.newBuilder(URI.create(base + "/api/scale/log"))
                        .header("Content-Type", "application/json; charset=utf-8")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, resp.statusCode(), resp.body());
        assertTrue(resp.body().contains("\"scalingDiameterCm\":14"), resp.body());
        assertTrue(resp.body().contains("0.045"), resp.body());
    }

    @Test
    void manifestEndpointRoundTrip() throws Exception {
        String truckJson = Files.readString(Path.of("samples/truck-001.json"));
        HttpResponse<String> resp = http.send(
                HttpRequest.newBuilder(URI.create(base + "/api/scale/manifest"))
                        .header("Content-Type", "application/json; charset=utf-8")
                        .POST(HttpRequest.BodyPublishers.ofString(truckJson, java.nio.charset.StandardCharsets.UTF_8))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, resp.statusCode(), resp.body());
        ManifestSheet sheet = Json.compactMapper().readValue(resp.body(), ManifestSheet.class);
        assertEquals(13, sheet.totalReportedLogs());
        assertEquals(12, sheet.includedLogs());
        assertEquals(10, sheet.groups().size());
        assertEquals("7535.07", sheet.totalAmount().toPlainString());
    }

    @Test
    void badRequestReturns400() throws Exception {
        HttpResponse<String> resp = http.send(
                HttpRequest.newBuilder(URI.create(base + "/api/scale/log"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{not json"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(400, resp.statusCode());
        assertTrue(resp.body().contains("error"));
    }
}
