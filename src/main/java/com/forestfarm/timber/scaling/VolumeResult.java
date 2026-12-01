package com.forestfarm.timber.scaling;

/**
 * 单根原木的材积计算结果。
 *
 * @param scalable      分级后的 D/L 组合是否落在 GB/T 4814-2013 查定范围内
 * @param branch        命中的公式分段（不可算时为 null）
 * @param rawVolumeM3   公式未修约原值（m³，供对账）
 * @param volumeM3      按标准位数修约后的单根材积（m³，即查表口径）
 * @param decimals      修约小数位
 * @param source        材积来源说明（官方公式 / 表内核对 / 超范围强制公式）
 * @param reason        不可算或告警原因
 */
public record VolumeResult(
        boolean scalable,
        VolumeBranch branch,
        double rawVolumeM3,
        double volumeM3,
        int decimals,
        String source,
        String reason) {

    public static VolumeResult outOfRange(String reason) {
        return new VolumeResult(false, null, 0.0, 0.0, 0,
                "GB/T 4814-2013 查定范围外", reason);
    }
}
