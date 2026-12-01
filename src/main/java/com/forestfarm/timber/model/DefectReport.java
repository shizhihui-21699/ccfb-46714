package com.forestfarm.timber.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 检尺员对一根原木上报的缺陷检量值（可选；未上报视为该项缺陷未发现）。
 *
 * <p>长度类尺寸单位为厘米（cm），直径类为厘米（cm，可到毫米小数）。
 * 检量口径见 GB/T 144：弯曲拱高与内曲水平长量至厘米、不足 1cm 舍去；
 * 腐朽直径/深度量至毫米、不足 1mm 舍去（由评定层统一截位）。
 *
 * @param archCm              弯曲最大拱高 h（cm）
 * @param innerLengthCm      弯曲内曲水平长 l（cm）
 * @param heartRotDiameterCm 小头心材腐朽调整成圆形后的腐朽直径（cm）
 * @param edgeRotDepthCm     边材腐朽最大径向深度（cm）
 * @param edgeArcHalf        边腐弧长是否不超过断面周长一半（为 true 时深度按 1/2 计）
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DefectReport(
        Double archCm,
        Double innerLengthCm,
        Double heartRotDiameterCm,
        Double edgeRotDepthCm,
        Boolean edgeArcHalf) {

    public boolean hasBend() {
        return archCm != null && innerLengthCm != null && archCm > 0 && innerLengthCm > 0;
    }

    public boolean hasHeartRot() {
        return heartRotDiameterCm != null && heartRotDiameterCm > 0;
    }

    public boolean hasEdgeRot() {
        return edgeRotDepthCm != null && edgeRotDepthCm > 0;
    }
}
