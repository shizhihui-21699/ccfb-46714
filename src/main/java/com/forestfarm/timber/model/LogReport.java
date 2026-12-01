package com.forestfarm.timber.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 检尺员在楞场对单根原木的上报记录。
 *
 * <p>核心尺寸：小头去皮短径 {@code shortDiameterCm}（必填，一律扣除树皮），
 * 以及与短径垂直相交的长径 {@code longDiameterCm}（断面近圆时可省略或与短径相同）；
 * {@code lengthM} 为两端断面间最短处直检的材长（米）。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LogReport(
        String logId,
        String speciesCode,
        Double shortDiameterCm,
        Double longDiameterCm,
        Double lengthM,
        DefectReport defects,
        String note) {
}
