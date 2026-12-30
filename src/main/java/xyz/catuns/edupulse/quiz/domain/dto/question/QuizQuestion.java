package xyz.catuns.edupulse.quiz.domain.dto.question;

import xyz.catuns.edupulse.quiz.bank.BankQuestion;
import xyz.catuns.edupulse.quiz.domain.entity.McqOptionSet;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * A question as a candidate sees it. It never says which choice is correct.
 *
 * @param intensity null when nobody has ranked the question
 * @param choices   empty for a prep question, which the candidate rates instead
 */
public record QuizQuestion(
        UUID id,
        int version,
        String text,
        List<String> tags,
        Integer intensity,
        List<Choice> choices
) {
    public record Choice(UUID choiceId, String value) {
    }

    /** Choices are shuffled, because editors may write the correct one first. A session always sees the same order. */
    public static QuizQuestion of(BankQuestion question, McqOptionSet options, UUID sessionId) {
        List<Choice> choices = new ArrayList<>();
        options.getOptions().forEach(option -> choices.add(new Choice(option.id(), option.text())));
        Collections.shuffle(choices, new Random(sessionId.getLeastSignificantBits() ^ options.getId()));
        return of(question, choices);
    }

    /** A question without choices. */
    public static QuizQuestion open(BankQuestion question) {
        return of(question, List.of());
    }

    private static QuizQuestion of(BankQuestion question, List<Choice> choices) {
        return new QuizQuestion(question.id(), question.version(), question.body(), question.tags(),
                question.intensity() == null ? null : question.intensity().value(), choices);
    }
}
