package xyz.catuns.edupulse.quiz.bank;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import xyz.catuns.edupulse.quiz.domain.entity.TagMode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Reads questions from the question bank. Any failure is a {@link QuestionBankUnavailableException}. */
@Slf4j
@Component
@RequiredArgsConstructor
public class QuestionBank {

    /* the bank's limits */
    static final int PAGE_SIZE = 100;
    static final int BATCH_SIZE = 200;

    private final QuestionBankClient client;

    /** Current versions, by question ID, of the active questions with these tags. */
    public Map<UUID, Integer> search(List<String> tagLabels, TagMode mode) {
        Map<UUID, Integer> versions = new LinkedHashMap<>();
        if (tagLabels.isEmpty()) {
            return versions; // no filter would match the whole bank
        }
        String tags = String.join(",", tagLabels);
        QuestionBankClient.Page page;
        int number = 0;
        do {
            int current = number++;
            page = call(() -> client.search(tags, mode.name().toLowerCase(), current, PAGE_SIZE));
            page.items().forEach(hit -> versions.put(hit.id(), hit.version()));
        } while ((long) number * PAGE_SIZE < page.total() && !page.items().isEmpty());
        return versions;
    }

    /** One page of a search. {@code questions} have no intensity. */
    public record Found(List<BankQuestion> questions, long total) {
    }

    /** Active questions matching the text and the tags. Without either, all of them, newest first. */
    public Found find(String text, List<String> tagLabels, TagMode mode, int page, int size) {
        String tags = tagLabels.isEmpty() ? null : String.join(",", tagLabels);
        QuestionBankClient.Found found = call(() -> client.find(text, tags, mode.name().toLowerCase(), page, size));
        return new Found(found.items(), found.total());
    }

    /** Current versions with tags and intensity, retired questions included. Unknown IDs are left out. */
    public List<BankQuestion> current(List<UUID> ids) {
        List<BankQuestion> questions = new ArrayList<>();
        for (int from = 0; from < ids.size(); from += BATCH_SIZE) {
            List<UUID> batch = ids.subList(from, Math.min(from + BATCH_SIZE, ids.size()));
            questions.addAll(call(() -> client.batchGet(
                    new QuestionBankClient.BatchRequest(batch, List.of("tags", "intensity")))).items());
        }
        return questions;
    }

    /** One version of a question, or empty when the bank has no such version. */
    public Optional<BankQuestion> version(UUID id, int version) {
        return call(() -> {
            try {
                return Optional.of(client.get(id, version));
            } catch (HttpClientErrorException.NotFound e) {
                return Optional.empty();
            }
        });
    }

    public IntensityScale currentScale() {
        return call(client::currentScale);
    }

    private static <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientException e) {
            log.error("Question bank call failed: {}", e.getMessage());
            throw new QuestionBankUnavailableException(e);
        }
    }
}
