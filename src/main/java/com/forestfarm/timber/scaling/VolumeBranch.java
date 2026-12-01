package com.forestfarm.timber.scaling;

/**
 * GB/T 4814-2013《原木材积表》的四段公式口径。
 *
 * <p>2013 版把短原木（L 0.5~1.9m）、超长/长原木（L 10.2~20.0m）纳入标准，
 * 与 2.0~10.0m 的常规原木使用不同公式；公式即表 1 数值的生成依据，
 * 本工程已用标准扫描表 100 余个格值逐格核对。
 */
public enum VolumeBranch {
    SMALL("小径原木", "V=0.7854·L·(D+0.45L+0.2)²/10000",
            "D 4~13 cm，L 2.0~10.0 m"),
    LARGE("原木", "V=0.7854·L·[D+0.5L+0.005L²+0.000125·L·(14-L)²·(D-10)]²/10000",
            "D 14~120 cm，L 2.0~10.0 m"),
    SHORT("短原木", "V=0.8·L·(D+0.5L)²/10000",
            "D 8~120 cm，L 0.5~1.9 m"),
    LONG("长原木", "V=0.8·L·(D+0.5L)²/10000",
            "D 14~120 cm，L 10.2~20.0 m");

    private final String displayName;
    private final String formula;
    private final String range;

    VolumeBranch(String displayName, String formula, String range) {
        this.displayName = displayName;
        this.formula = formula;
        this.range = range;
    }

    public String displayName() {
        return displayName;
    }

    public String formula() {
        return formula;
    }

    public String range() {
        return range;
    }

    /** 标准修约位数：检尺径 4~7cm 保留四位小数，8cm 以上保留三位。 */
    public static int decimalsFor(int scalingDiameterCm) {
        return scalingDiameterCm < 8 ? 4 : 3;
    }
}
