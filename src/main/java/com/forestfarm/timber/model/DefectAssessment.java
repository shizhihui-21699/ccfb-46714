package com.forestfarm.timber.model;

/**
 * 单项缺陷的评定结果。
 *
 * @param defect       缺陷名称（弯曲/心材腐朽/边材腐朽）
 * @param metricName   检量指标说明
 * @param metricPercent 折算后的百分率数值
 * @param grade        按该缺陷限度应评等级
 * @param rule         命中的限度规则描述
 */
public record DefectAssessment(
        String defect,
        String metricName,
        double metricPercent,
        Grade grade,
        String rule) {
}
