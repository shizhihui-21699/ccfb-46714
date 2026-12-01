package com.forestfarm.timber.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.forestfarm.timber.config.ConfigLoader;
import com.forestfarm.timber.config.Json;
import com.forestfarm.timber.manifest.ManifestService;
import com.forestfarm.timber.manifest.ManifestSheet;
import com.forestfarm.timber.model.LogReport;
import com.forestfarm.timber.model.ScaledLog;
import com.forestfarm.timber.model.TruckManifest;
import com.forestfarm.timber.policy.DefectPolicy;
import com.forestfarm.timber.pricing.PriceBook;
import com.forestfarm.timber.pricing.PriceQuote;
import com.forestfarm.timber.scaling.ScalingEngine;
import com.forestfarm.timber.scaling.VolumeCalculator;
import com.forestfarm.timber.scaling.VolumeResult;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * 木材检尺 HTTP 服务（JDK 内置 HttpServer，无外部 Web 框架）。
 *
 * <pre>
 * GET  /health                         健康检查
 * GET  /api/volume?d=20&l=4            检尺径/长（须为进级后值）材积查询
 * POST /api/scale/log?policy=default   单根上报 → 完整检尺结果（含等级与参考计价）
 * POST /api/scale/manifest?policy=default  一车上报 → 检尺码单（分组计价/异常/合计）
 * GET  /api/policy                     当前缺陷策略与价格本版本
 * </pre>
 * 请求/响应均为 UTF-8 JSON。生产部署可前置 Nginx/HTTPS，或在本类外包一层 Spring Boot。
 */
public final class ScaleHttpServer {

    private final ConfigLoader.AppConfig config;
    private final ScalingEngine engine = new ScalingEngine();
    private final ManifestService manifestService = new ManifestService(engine);
    private final VolumeCalculator volumeCalculator = new VolumeCalculator();
    private final ObjectMapper mapper = Json.compactMapper();

    private HttpServer server;

    public ScaleHttpServer(ConfigLoader.AppConfig config) {
        this.config = config;
    }

    public ScaleHttpServer start(String host, int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.createContext("/health", this::handleHealth);
        server.createContext("/api/volume", this::handleVolume);
        server.createContext("/api/scale/log", this::handleScaleLog);
        server.createContext("/api/scale/manifest", this::handleManifest);
        server.createContext("/api/policy", this::handlePolicy);
        server.createContext("/", this::handleRoot);
        server.setExecutor(Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "timber-http");
            t.setDaemon(true);
            return t;
        }));
        server.start();
        return this;
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    public int port() {
        return server == null ? -1 : server.getAddress().getPort();
    }

    // ---------------- handlers ----------------

    private void handleHealth(HttpExchange ex) throws IOException {
        writeJson(ex, 200, Map.of(
                "status", "ok",
                "service", "timber-scaling",
                "policy", config.policy().version,
                "priceBook", config.priceBook().version == null ? "custom" : config.priceBook().version));
    }

    private void handleRoot(HttpExchange ex) throws IOException {
        if ("GET".equalsIgnoreCase(ex.getRequestMethod())) {
            writeJson(ex, 200, Map.of(
                    "name", "timber-scaling",
                    "endpoints", new String[]{
                            "GET /health",
                            "GET /api/volume?d=<cm>&l=<m>",
                            "POST /api/scale/log",
                            "POST /api/scale/manifest",
                            "GET /api/policy"}));
        } else {
            writeError(ex, 405, "Method Not Allowed");
        }
    }

    private void handlePolicy(HttpExchange ex) throws IOException {
        writeJson(ex, 200, Map.of(
                "defaultPolicy", config.policy().version,
                "deductionPolicy", config.deductionPolicy().version,
                "priceBookVersion", config.priceBook().version == null ? "custom" : config.priceBook().version,
                "configDir", config.configDir() == null ? "(classpath defaults)" : config.configDir().toString()));
    }

    private void handleVolume(HttpExchange ex) throws IOException {
        try {
            Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
            int d = Integer.parseInt(q.getOrDefault("d", q.get("D")));
            double l = Double.parseDouble(q.getOrDefault("l", q.get("L")));
            VolumeResult result = volumeCalculator.calculate(d, l);
            writeJson(ex, result.scalable() ? 200 : 422, result);
        } catch (Exception e) {
            writeError(ex, 400, "参数错误：" + e.getMessage());
        }
    }

    private void handleScaleLog(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            writeError(ex, 405, "请使用 POST");
            return;
        }
        try {
            LogReport report = mapper.readValue(ex.getRequestBody().readAllBytes(), LogReport.class);
            DefectPolicy policy = policyFor(ex);
            ScaledLog sl = engine.scale(report, policy, ScalingEngine.OutOfRangePolicy.MANUAL_REVIEW);
            PriceQuote quote = config.priceBook().quote(report.speciesCode(), sl.finalGrade());
            if (quote != null && quote.unitPrice() != null && sl.includedInSheet()) {
                var amount = java.math.BigDecimal.valueOf(sl.settleVolumeM3())
                        .multiply(quote.unitPrice())
                        .setScale(2, java.math.RoundingMode.HALF_UP);
                sl = sl.withPricing(quote.speciesName(), quote.group(), quote.unitPrice(), amount, quote.priceSource());
            }
            writeJson(ex, sl.includedInSheet() ? 200 : 422, sl);
        } catch (Exception e) {
            writeError(ex, 400, "检尺失败：" + rootMessage(e));
        }
    }

    private void handleManifest(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            writeError(ex, 405, "请使用 POST");
            return;
        }
        try {
            TruckManifest manifest = mapper.readValue(ex.getRequestBody().readAllBytes(), TruckManifest.class);
            DefectPolicy policy = policyFor(ex);
            ManifestSheet sheet = manifestService.build(manifest, policy, config.priceBook(),
                    ScalingEngine.OutOfRangePolicy.MANUAL_REVIEW);
            writeJson(ex, 200, sheet);
        } catch (Exception e) {
            writeError(ex, 400, "码单生成失败：" + rootMessage(e));
        }
    }

    private DefectPolicy policyFor(HttpExchange ex) {
        String name = parseQuery(ex.getRequestURI().getRawQuery()).get("policy");
        if (name == null) {
            return config.policy();
        }
        return ConfigLoader.loadPolicyByName(config.configDir(), name);
    }

    // ---------------- helpers ----------------

    private static Map<String, String> parseQuery(String raw) {
        java.util.HashMap<String, String> map = new java.util.HashMap<>();
        if (raw == null || raw.isBlank()) {
            return map;
        }
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            String k = eq < 0 ? pair : pair.substring(0, eq);
            String v = eq < 0 ? "" : pair.substring(eq + 1);
            map.put(java.net.URLDecoder.decode(k, StandardCharsets.UTF_8),
                    java.net.URLDecoder.decode(v, StandardCharsets.UTF_8));
        }
        return map;
    }

    private void writeJson(HttpExchange ex, int status, Object body) throws IOException {
        byte[] bytes = mapper.writeValueAsBytes(body);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private void writeError(HttpExchange ex, int status, String message) throws IOException {
        writeJson(ex, status, Map.of("error", message));
    }

    private static String rootMessage(Throwable e) {
        Throwable cur = e;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        return cur.getMessage() == null ? e.getClass().getSimpleName() : cur.getMessage();
    }
}
