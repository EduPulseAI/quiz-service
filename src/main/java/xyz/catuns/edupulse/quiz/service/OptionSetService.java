package xyz.catuns.edupulse.quiz.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import xyz.catuns.edupulse.quiz.domain.dto.option.WriteOptionSetRequest;
import xyz.catuns.edupulse.quiz.domain.entity.McqOptionSet;
import xyz.catuns.edupulse.quiz.domain.repository.McqOptionSetRepository;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OptionSetService {

    private final McqOptionSetRepository repository;

    public McqOptionSet write(UUID questionId, int version, WriteOptionSetRequest request, UUID author) {
        List<McqOptionSet.Option> options = new ArrayList<>();
        UUID correct = null;
        for (WriteOptionSetRequest.Option option : request.options()) {
            UUID id = UUID.randomUUID();
            options.add(new McqOptionSet.Option(id, option.text().strip()));
            if (option.correct()) {
                correct = id;
            }
        }
        return repository.save(McqOptionSet.builder()
                .questionId(questionId)
                .questionVersion(version)
                .options(options)
                .correctOptionId(correct)
                .explanation(request.explanation())
                .source(request.source())
                .createdBy(author)
                .build());
    }

    public McqOptionSet current(UUID questionId, int version) {
        return repository.findFirstByQuestionIdAndQuestionVersionOrderByIdDesc(questionId, version)
                .orElseThrow(() -> new NotFoundException("No options for this question version"));
    }
}
