package com.forestfarm.timber.policy;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.forestfarm.timber.model.Grade;

import java.util.List;

/**
 * 缺陷降等/扣尺策略（外部 JSON 可配置）。默认阶梯取自 GB/T 143-2006 表 1：
 * 弯曲 1.5%/3%/6%；小头心腐 0/40%/60%；边腐 0/10%/20%；超过最高限度评等外。
 *
 * <p>{@code applyRotAreaDeduction=false} 时只降等、按等级价格计价（国标分等口径）；
 * 置 true 时另对心腐按 {@code (d_rot/D)^2} 扣减结算材积（本场扣尺口径）。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class DefectPolicy {

    public String version;
    public boolean combineHeartAndEdgeRotDowngrade = true;
    public boolean applyRotAreaDeduction = false;
    public double maxDeductionRate = 0.80;
    public BandRule bend;
    public BandRule heartRot;
    public BandRule edgeRot;

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BandRule(String metric, List<Band> bands) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Band(double upToPercent, String grade) {
        public Grade gradeEnum() {
            return Grade.fromLabel(grade);
        }
    }

    /** 按百分率命中的限度档（bands 按 upToPercent 升序，含上界；边界值就高不就低）。 */
    public Band matchedBand(BandRule rule, double percent) {
        if (rule == null || rule.bands() == null || rule.bands().isEmpty()) {
            throw new IllegalStateException("缺陷策略缺少限度档配置");
        }
        double eps = 1e-9;
        for (Band band : rule.bands()) {
            if (percent <= band.upToPercent() + eps) {
                return band;
            }
        }
        return rule.bands().get(rule.bands().size() - 1);
    }

    public Grade gradeFor(BandRule rule, double percent) {
        return matchedBand(rule, percent).gradeEnum();
    }

    /** 代码内置的 GB/T 143-2006 默认策略（配置文件缺失时兜底，也供测试直接使用）。 */
    public static DefectPolicy standard() {
        DefectPolicy p = new DefectPolicy();
        p.version = "内置默认：GB/T 143-2006 表1";
        p.combineHeartAndEdgeRotDowngrade = true;
        p.applyRotAreaDeduction = false;
        p.maxDeductionRate = 0.80;
        p.bend = new BandRule("最大弯曲拱高/内曲水平长 ×100%", List.of(
                new Band(1.5, Grade.G1.label()),
                new Band(3.0, Grade.G2.label()),
                new Band(6.0, Grade.G3.label()),
                new Band(100.0, Grade.OUT.label())));
        p.heartRot = new BandRule("心腐直径/检尺径 ×100%（小头一等不允许）", List.of(
                new Band(0.0, Grade.G1.label()),
                new Band(40.0, Grade.G2.label()),
                new Band(60.0, Grade.G3.label()),
                new Band(100.0, Grade.OUT.label())));
        p.edgeRot = new BandRule("边腐径向深度/检尺径 ×100%", List.of(
                new Band(0.0, Grade.G1.label()),
                new Band(10.0, Grade.G2.label()),
                new Band(20.0, Grade.G3.label()),
                new Band(100.0, Grade.OUT.label())));
        return p;
    }

    /** 扣尺口径策略：在降等阶梯基础上启用心腐面积扣减。 */
    public static DefectPolicy deduction() {
        DefectPolicy p = standard();
        p.version = "内置扣尺口径：GB/T 143 阶梯 + 心腐面积扣尺";
        p.applyRotAreaDeduction = true;
        return p;
    }
}
