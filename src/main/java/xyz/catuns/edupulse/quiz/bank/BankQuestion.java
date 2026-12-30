package xyz.catuns.edupulse.quiz.bank;

import java.util.List;
import java.util.UUID;

/** One version of a question, as the bank returns it. {@code intensity} is null when nobody has assessed it. */
public record BankQuestion(UUID id, int version, String body, List<String> tags, boolean isActive, Intensity intensity) {

    public record Intensity(int value, int scaleVersion) {
    }

    /** The intensity on the given scale, or null when unranked. A value from another scale means nothing on this one. */
    public Integer intensityOn(IntensityScale scale) {
        return intensity == null || intensity.scaleVersion() != scale.scaleVersion() ? null : intensity.value();
    }
}
