package xyz.catuns.edupulse.quiz.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import xyz.catuns.edupulse.quiz.bank.BankQuestion;
import xyz.catuns.edupulse.quiz.bank.QuestionBank;
import xyz.catuns.edupulse.quiz.domain.dto.option.QuestionSearchResponse;
import xyz.catuns.edupulse.quiz.domain.dto.option.WriteOptionSetRequest;
import xyz.catuns.edupulse.quiz.domain.entity.McqOptionSet;
import xyz.catuns.edupulse.quiz.domain.entity.TagMode;
import xyz.catuns.edupulse.quiz.domain.repository.McqOptionSetRepository;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OptionSetService {

    private final McqOptionSetRepository repository;
    private final QuestionBank bank;
    private final QuestionPool pool;

    public McqOptionSet write(UUID questionId, int version, WriteOptionSetRequest request, UUID author) {
        if (bank.version(questionId, version).isEmpty()) {
            throw new NotFoundException("The question bank has no such question version");
        }
        List<McqOptionSet.Option> options = new ArrayList<>();
        UUID correct = null;
        for (WriteOptionSetRequest.Option option : request.options()) {
            UUID id = UUID.randomUUID();
            options.add(new McqOptionSet.Option(id, option.text().strip()));
            if (option.correct()) {
                correct = id;
            }
        }
        McqOptionSet saved = repository.save(McqOptionSet.builder()
                .questionId(questionId)
                .questionVersion(version)
                .options(options)
                .correctOptionId(correct)
                .explanation(request.explanation())
                .source(request.source())
                .createdBy(author)
                .build());
        pool.clear();
        return saved;
    }

    /** Searches the bank and marks the questions whose current version already has options. */
    public QuestionSearchResponse search(String text, List<String> tags, TagMode mode, int page, int size) {
        QuestionBank.Found found = bank.find(text, tags, mode, page, size);
        Set<McqOptionSetRepository.VersionRef> written = new HashSet<>(repository.findVersionsWithOptions(
                found.questions().stream().map(BankQuestion::id).toList()));
        return new QuestionSearchResponse(found.questions().stream()
                .map(question -> new QuestionSearchResponse.Item(question.id(), question.version(), question.body(),
                        question.tags(), written.contains(
                                new McqOptionSetRepository.VersionRef(question.id(), question.version()))))
                .toList(), page, size, found.total());
    }

    public McqOptionSet current(UUID questionId, int version) {
        return repository.findFirstByQuestionIdAndQuestionVersionOrderByIdDesc(questionId, version)
                .orElseThrow(() -> new NotFoundException("No options for this question version"));
    }
}
