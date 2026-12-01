package com.forestfarm.timber.cli;

import com.forestfarm.timber.config.ConfigLoader;
import com.forestfarm.timber.config.Json;
import com.forestfarm.timber.manifest.ManifestService;
import com.forestfarm.timber.manifest.ManifestSheet;
import com.forestfarm.timber.model.LogReport;
import com.forestfarm.timber.model.TruckManifest;
import com.forestfarm.timber.policy.DefectPolicy;
import com.forestfarm.timber.report.SheetFormatter;
import com.forestfarm.timber.scaling.ScalingEngine;
import com.forestfarm.timber.web.ScaleHttpServer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;

/**
 * 木材检尺服务命令行入口。
 *
 * <pre>
 *   timber-scaling sheet  &lt;truck.json&gt; [--config-dir DIR] [--policy default|deduction]
 *                         [--json out.json] [--csv out.csv]
 *   timber-scaling scale  &lt;log.json&gt;      [--config-dir DIR] [--policy default|deduction]
 *   timber-scaling serve  [--host 127.0.0.1] [--port 8080] [--config-dir DIR]
 *   timber-scaling version
 * </pre>
 */
public final class ManifestCli {

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || "-h".equals(args[0]) || "--help".equals(args[0]) || "help".equals(args[0])) {
            usage();
            return;
        }
        String command = args[0];
        String[] rest = new String[args.length - 1];
        System.arraycopy(args, 1, rest, 0, rest.length);
        switch (command) {
            case "version", "--version", "-v" -> System.out.println("timber-scaling 1.0.0 (GB/T 4814-2013 / GB/T 144 / GB/T 143-2006)");
            case "sheet" -> sheet(rest);
            case "scale" -> scale(rest);
            case "serve" -> serve(rest);
            default -> {
                System.err.println("未知命令: " + command);
                usage();
                System.exit(2);
            }
        }
    }

    private static void sheet(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("用法: timber-scaling sheet <truck.json> [选项]");
            System.exit(2);
        }
        Path input = Path.of(args[0]);
        Path configDir = pathOption(args, "--config-dir");
        String policyName = option(args, "--policy");
        Path jsonOut = pathOption(args, "--json");
        Path csvOut = pathOption(args, "--csv");

        ConfigLoader.AppConfig config = ConfigLoader.load(configDir);
        DefectPolicy policy = policyName == null ? config.policy()
                : ConfigLoader.loadPolicyByName(config.configDir(), policyName);

        TruckManifest manifest = Json.read(input, TruckManifest.class);
        ManifestSheet sheet = new ManifestService().build(manifest, policy, config.priceBook(),
                ScalingEngine.OutOfRangePolicy.MANUAL_REVIEW);

        System.out.print(SheetFormatter.formatText(sheet));

        if (jsonOut != null) {
            Files.writeString(jsonOut, Json.toPretty(sheet), StandardCharsets.UTF_8);
            System.err.println("码单 JSON 已写出: " + jsonOut.toAbsolutePath());
        }
        if (csvOut != null) {
            Files.writeString(csvOut, SheetFormatter.toCsv(sheet), StandardCharsets.UTF_8);
            System.err.println("明细 CSV 已写出: " + csvOut.toAbsolutePath());
        }
        // 有异常时以退出码 3 提示（CI/调度可感知），但码单已正常产出
        if (!sheet.exceptions().isEmpty()) {
            System.exit(3);
        }
    }

    private static void scale(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("用法: timber-scaling scale <log.json> [选项]");
            System.exit(2);
        }
        Path input = Path.of(args[0]);
        Path configDir = pathOption(args, "--config-dir");
        String policyName = option(args, "--policy");
        ConfigLoader.AppConfig config = ConfigLoader.load(configDir);
        DefectPolicy policy = policyName == null ? config.policy()
                : ConfigLoader.loadPolicyByName(config.configDir(), policyName);

        LogReport report = Json.read(input, LogReport.class);
        var result = new ScalingEngine().scale(report, policy, ScalingEngine.OutOfRangePolicy.MANUAL_REVIEW);
        System.out.println(Json.toPretty(result));
        if (!result.includedInSheet()) {
            System.exit(3);
        }
    }

    private static void serve(String[] args) throws Exception {
        String host = optionOrDefault(args, "--host", "127.0.0.1");
        int port = Integer.parseInt(optionOrDefault(args, "--port",
                System.getenv().getOrDefault("TIMBER_PORT", "8080")));
        Path configDir = pathOption(args, "--config-dir");
        ConfigLoader.AppConfig config = ConfigLoader.load(configDir);

        ScaleHttpServer server = new ScaleHttpServer(config).start(host, port);
        System.out.println("木材检尺服务已启动: http://" + host + ":" + server.port());
        System.out.println("配置目录: " + (config.configDir() == null ? "classpath 内置默认" : config.configDir()));
        System.out.println("策略: " + config.policy().version);
        System.out.println("按 Ctrl+C 停止");
        CountDownLatch latch = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop();
            latch.countDown();
        }));
        latch.await();
    }

    private static String option(String[] args, String name) {
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals(name)) {
                return args[i + 1];
            }
        }
        return null;
    }

    private static Path pathOption(String[] args, String name) {
        String value = option(args, name);
        return value == null ? null : Path.of(value);
    }

    private static String optionOrDefault(String[] args, String name, String def) {
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals(name)) {
                return args[i + 1];
            }
        }
        return def;
    }

    private static void usage() {
        System.out.println("""
                木材检尺服务 timber-scaling 1.0.0
                依据 GB/T 4814-2013 原木材积表、GB/T 144 原木检验、GB/T 143-2006 锯切用原木

                用法:
                  timber-scaling sheet <truck.json> [--config-dir DIR] [--policy default|deduction]
                                                     [--json out.json] [--csv out.csv]
                      对一车原木生成检尺码单（文本打印，可选 JSON/CSV 导出）
                  timber-scaling scale <log.json> [--config-dir DIR] [--policy default|deduction]
                      单根原木试算，输出完整检尺 JSON
                  timber-scaling serve [--host H] [--port P] [--config-dir DIR]
                      启动 HTTP 服务（默认 127.0.0.1:8080）
                  timber-scaling version

                示例:
                  ./gradlew run --args='sheet samples/truck-001.json --csv build/码单.csv'
                  java -cp build/install/timber-scaling/lib/* \\
                      com.forestfarm.timber.cli.ManifestCli sheet samples/truck-001.json
                """);
    }
}
