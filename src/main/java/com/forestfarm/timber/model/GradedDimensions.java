package com.forestfarm.timber.model;

/**
 * 检尺维度（检尺径、检尺长）的确定结果，完整保留中间量以便码单追溯与对账。
 */
public record GradedDimensions(
        double measuredShortCm,
        double measuredLongCm,
        double rawDifferenceCm,
        Basis basis,
        double preGradeDiameterCm,
        int scalingDiameterCm,
        double measuredLengthM,
        double lengthCmTruncatedM,
        double scalingLengthM,
        double lengthTailDiscardedM) {

    /** 检尺径取值依据：短径进舍，或长短径平均后进舍。 */
    public enum Basis {
        SHORT("长短径差<2cm，以小头去皮短径进舍为检尺径"),
        AVERAGE("长短径差≥2cm，以长短径平均数进舍为检尺径");

        private final String description;

        Basis(String description) {
            this.description = description;
        }

        public String description() {
            return description;
        }
    }
}
