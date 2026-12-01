package com.forestfarm.timber.config;

import com.forestfarm.timber.policy.DefectPolicy;
import com.forestfarm.timber.pricing.PriceBook;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 配置加载：优先外部配置目录（{@code --config-dir} 或环境变量 TIMBER_CONFIG_DIR
 * 或工作目录下 {@code config/}），外部缺失的文件回退到 classpath 内置默认，
 * 再不行使用代码内置策略，保证服务在任何目录都能启动。
 */
public final class ConfigLoader {

    public static final String PRICE_FILE = "species-prices.json";
    public static final String POLICY_FILE = "defect-policy.json";
    public static final String DEDUCTION_POLICY_FILE = "defect-policy-deduction.json";

    private ConfigLoader() {
    }

    public record AppConfig(Path configDir, PriceBook priceBook,
                            DefectPolicy policy, DefectPolicy deductionPolicy) {
    }

    public static AppConfig load(Path overrideDir) {
        Path dir = resolveConfigDir(overrideDir);
        PriceBook priceBook = loadPriceBook(dir);
        DefectPolicy policy = loadPolicy(dir, POLICY_FILE, DefectPolicy.standard());
        DefectPolicy deduction = loadPolicy(dir, DEDUCTION_POLICY_FILE, DefectPolicy.deduction());
        return new AppConfig(dir, priceBook, policy, deduction);
    }

    /** 按名称加载策略文件（CLI 的 --policy 参数使用）。 */
    public static DefectPolicy loadPolicyByName(Path configDir, String name) {
        String file = switch (name == null ? "default" : name.trim().toLowerCase()) {
            case "default", "standard", "国标", "降等" -> POLICY_FILE;
            case "deduction", "deduct", "扣尺" -> DEDUCTION_POLICY_FILE;
            default -> name.endsWith(".json") ? name : name + ".json";
        };
        return loadPolicy(resolveConfigDir(configDir), file, DefectPolicy.standard());
    }

    private static Path resolveConfigDir(Path override) {
        if (override != null) {
            return override;
        }
        String env = System.getenv("TIMBER_CONFIG_DIR");
        if (env != null && !env.isBlank()) {
            return Path.of(env);
        }
        Path local = Path.of("config");
        return Files.isDirectory(local) ? local.toAbsolutePath() : null;
    }

    private static PriceBook loadPriceBook(Path dir) {
        if (dir != null) {
            Path f = dir.resolve(PRICE_FILE);
            if (Files.isRegularFile(f)) {
                try {
                    return Json.read(f, PriceBook.class);
                } catch (IOException e) {
                    throw new IllegalStateException("价格本解析失败: " + f + " : " + e.getMessage(), e);
                }
            }
        }
        try {
            return Json.readResource("/config/" + PRICE_FILE, PriceBook.class);
        } catch (IOException e) {
            return new PriceBook();
        }
    }

    private static DefectPolicy loadPolicy(Path dir, String file, DefectPolicy fallback) {
        if (dir != null) {
            Path f = dir.resolve(file);
            if (Files.isRegularFile(f)) {
                try {
                    return Json.read(f, DefectPolicy.class);
                } catch (IOException e) {
                    throw new IllegalStateException("缺陷策略解析失败: " + f + " : " + e.getMessage(), e);
                }
            }
        }
        try {
            return Json.readResource("/config/" + file, DefectPolicy.class);
        } catch (IOException e) {
            return fallback;
        }
    }
}
