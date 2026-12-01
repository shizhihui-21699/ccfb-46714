package com.forestfarm.timber.pricing;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.forestfarm.timber.model.Grade;
import com.forestfarm.timber.model.SpeciesCatalog;
import com.forestfarm.timber.model.SpeciesGroup;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 树种 × 等级价格本。计价优先级：
 * 树种协议价（该树种各等级）→ 树种大类默认价（针叶/阔叶）→ 全场默认价。
 * 价格本为外部 JSON，林场价格科可随时调整，无需改代码。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class PriceBook {

    public String version;
    public String currency;
    public String priceUnit;
    public List<SpeciesPrice> species;
    public Map<String, Map<String, BigDecimal>> groupDefaultPrices;
    public Map<String, BigDecimal> globalDefaultPrices;

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SpeciesPrice(
            String code,
            String name,
            String group,
            Map<String, BigDecimal> prices) {

        public SpeciesGroup groupEnum() {
            return SpeciesGroup.fromCode(group);
        }
    }

    /**
     * 按树种代码与最终等级查单价；任何一层都缺价时返回 null（码单标记价格不完整，不中断出单）。
     */
    public PriceQuote quote(String speciesCode, Grade grade) {
        String gradeLabel = grade.label();
        if (species != null) {
            for (SpeciesPrice sp : species) {
                if (sp.code() != null && sp.code().equalsIgnoreCase(speciesCode.trim())) {
                    BigDecimal p = sp.prices() == null ? null : sp.prices().get(gradeLabel);
                    if (p != null) {
                        return new PriceQuote(sp.code(), sp.name(), sp.groupEnum(), p,
                                "树种协议价：" + sp.name() + "·" + gradeLabel);
                    }
                    // 树种已建档但该等级缺价，继续向大类/全场兜底
                    break;
                }
            }
        }

        SpeciesGroup group = SpeciesCatalog.groupOf(speciesCode);
        if (group != null && groupDefaultPrices != null) {
            Map<String, BigDecimal> gm = groupDefaultPrices.get(group.name());
            if (gm != null) {
                BigDecimal p = gm.get(gradeLabel);
                if (p != null) {
                    return new PriceQuote(speciesCode, SpeciesCatalog.nameOf(speciesCode), group, p,
                            "大类默认价：" + group.label() + "·" + gradeLabel);
                }
            }
        }
        if (globalDefaultPrices != null) {
            BigDecimal p = globalDefaultPrices.get(gradeLabel);
            if (p != null) {
                return new PriceQuote(speciesCode, SpeciesCatalog.nameOf(speciesCode), group, p,
                        "全场默认价：" + gradeLabel);
            }
        }
        return null;
    }
}
