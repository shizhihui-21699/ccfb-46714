package com.forestfarm.timber.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/** 树种大类：缺陷限度表中针叶树与阔叶树部分指标分列。 */
public enum SpeciesGroup {
    CONIFER("针叶树"),
    BROADLEAF("阔叶树");

    private final String label;

    SpeciesGroup(String label) {
        this.label = label;
    }

    @JsonValue
    public String label() {
        return label;
    }

    @JsonCreator
    public static SpeciesGroup fromCode(String code) {
        if (code == null) {
            return null;
        }
        return switch (code.trim().toUpperCase()) {
            case "CONIFER", "C", "针叶", "针叶树" -> CONIFER;
            case "BROADLEAF", "B", "BROAD", "阔叶", "阔叶树" -> BROADLEAF;
            default -> null;
        };
    }
}
