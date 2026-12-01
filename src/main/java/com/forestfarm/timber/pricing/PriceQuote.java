package com.forestfarm.timber.pricing;

import com.forestfarm.timber.model.Grade;
import com.forestfarm.timber.model.SpeciesGroup;

import java.math.BigDecimal;

/**
 * 一次单价查询结果。
 *
 * @param priceSource 价格来源（树种协议价 / 大类默认价 / 全场默认价），写入码单便于核价
 */
public record PriceQuote(
        String speciesCode,
        String speciesName,
        SpeciesGroup group,
        BigDecimal unitPrice,
        String priceSource) {
}
