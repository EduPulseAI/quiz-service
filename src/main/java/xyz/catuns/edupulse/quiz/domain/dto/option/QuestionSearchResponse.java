package xyz.catuns.edupulse.quiz.domain.dto.option;

import java.util.List;
import java.util.UUID;

/** A page of the bank's active questions, for editors choosing one to write options for. */
public record QuestionSearchResponse(List<Item> items, int page, int size, long total) {

    /** @param hasOptions whether this version has an option set. Options for an earlier version do not count. */
    public record Item(UUID id, int version, String text, List<String> tags, boolean hasOptions) {
    }
}
