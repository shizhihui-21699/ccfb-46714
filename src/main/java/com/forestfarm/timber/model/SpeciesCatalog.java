package com.forestfarm.timber.model;

import java.util.Map;

/**
 * 常用树种代码与大类目录（与 config/species-prices.json 对应）。
 * 价格本中已有的树种以价格本名称/大类为准；价格本未收录的代码用本目录兜底识别。
 */
public final class SpeciesCatalog {

    private static final Map<String, SpeciesInfo> CATALOG = Map.ofEntries(
            Map.entry("SHANMU", new SpeciesInfo("杉木", SpeciesGroup.CONIFER)),
            Map.entry("MAWEISONG", new SpeciesInfo("马尾松", SpeciesGroup.CONIFER)),
            Map.entry("LUOYESONG", new SpeciesInfo("落叶松", SpeciesGroup.CONIFER)),
            Map.entry("HONGSONG", new SpeciesInfo("红松", SpeciesGroup.CONIFER)),
            Map.entry("ZHANGZISONG", new SpeciesInfo("樟子松", SpeciesGroup.CONIFER)),
            Map.entry("YUNSHAN", new SpeciesInfo("云杉", SpeciesGroup.CONIFER)),
            Map.entry("LENGSHAN", new SpeciesInfo("冷杉", SpeciesGroup.CONIFER)),
            Map.entry("YUNNANSONG", new SpeciesInfo("云南松/思茅松", SpeciesGroup.CONIFER)),
            Map.entry("BAIMU", new SpeciesInfo("柏木", SpeciesGroup.CONIFER)),
            Map.entry("LIMU", new SpeciesInfo("栎木(柞木)", SpeciesGroup.BROADLEAF)),
            Map.entry("HUAMU", new SpeciesInfo("桦木", SpeciesGroup.BROADLEAF)),
            Map.entry("YANGMU", new SpeciesInfo("杨木", SpeciesGroup.BROADLEAF)),
            Map.entry("FENGXIANG", new SpeciesInfo("枫香", SpeciesGroup.BROADLEAF)),
            Map.entry("DUANMU", new SpeciesInfo("椴木", SpeciesGroup.BROADLEAF)),
            Map.entry("SHUIQULIU", new SpeciesInfo("水曲柳", SpeciesGroup.BROADLEAF)),
            Map.entry("HEMU", new SpeciesInfo("荷木", SpeciesGroup.BROADLEAF)),
            Map.entry("PAOTONG", new SpeciesInfo("泡桐", SpeciesGroup.BROADLEAF)),
            Map.entry("ZHANGMU", new SpeciesInfo("樟木", SpeciesGroup.BROADLEAF)),
            Map.entry("NANMU", new SpeciesInfo("楠木", SpeciesGroup.BROADLEAF)),
            Map.entry("ZAMU", new SpeciesInfo("杂木", SpeciesGroup.BROADLEAF))
    );

    private SpeciesCatalog() {
    }

    public record SpeciesInfo(String name, SpeciesGroup group) {
    }

    public static SpeciesInfo infoOf(String code) {
        if (code == null) {
            return null;
        }
        return CATALOG.get(code.trim().toUpperCase());
    }

    public static String nameOf(String code) {
        SpeciesInfo info = infoOf(code);
        return info == null ? (code == null ? "未填报树种" : code) : info.name();
    }

    public static SpeciesGroup groupOf(String code) {
        SpeciesInfo info = infoOf(code);
        return info == null ? null : info.group();
    }
}
