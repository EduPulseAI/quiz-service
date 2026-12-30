package xyz.catuns.edupulse.quiz.bank;

/** The bank's current intensity scale. */
public record IntensityScale(int scaleVersion, int minValue, int maxValue) {

    public int midpoint() {
        return Math.floorDiv(minValue + maxValue, 2);
    }

    public int clamp(int value) {
        return Math.clamp(value, minValue, maxValue);
    }
}
