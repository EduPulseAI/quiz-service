package xyz.catuns.edupulse.quiz.bank;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

import java.util.List;
import java.util.UUID;

/**
 * The question bank endpoints this service reads (docs/schemas/rest-api-reference.md in the question-bank
 * repository). Calls carry a token this service signs about itself, never the student's. Use {@link QuestionBank}.
 */
@HttpExchange("/api/v1")
interface QuestionBankClient {

    @GetExchange("/questions")
    Page search(@RequestParam String tags, @RequestParam String tagMode, @RequestParam int page, @RequestParam int size);

    @GetExchange("/questions")
    Found find(@RequestParam(required = false) String q, @RequestParam(required = false) String tags,
               @RequestParam String tagMode, @RequestParam int page, @RequestParam int size);

    @GetExchange("/questions/{id}?include=intensity")
    BankQuestion get(@PathVariable UUID id, @RequestParam int version);

    @PostExchange("/questions:batch-get")
    Batch batchGet(@RequestBody BatchRequest request);

    @GetExchange("/intensity-scales/current")
    IntensityScale currentScale();

    record Page(List<Hit> items, long total) {
    }

    record Hit(UUID id, int version) {
    }

    record Found(List<BankQuestion> items, long total) {
    }

    record BatchRequest(List<UUID> ids, List<String> include) {
    }

    record Batch(List<BankQuestion> items) {
    }
}
