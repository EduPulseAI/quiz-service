package xyz.catuns.edupulse.quiz.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import xyz.catuns.edupulse.quiz.bank.BankQuestion;
import xyz.catuns.edupulse.quiz.bank.IntensityScale;
import xyz.catuns.edupulse.quiz.bank.QuestionBank;
import xyz.catuns.edupulse.quiz.domain.entity.McqOptionSet;
import xyz.catuns.edupulse.quiz.domain.entity.Topic;
import xyz.catuns.edupulse.quiz.domain.repository.McqOptionSetRepository;
import xyz.catuns.edupulse.quiz.domain.repository.TopicRepository;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Chooses quiz questions: the bank's questions with a topic's tags whose current version has an option set.
 * The candidates of a topic are cached for an hour. The chosen one is checked with the bank again, so a question
 * that was retired or edited since is never served.
 */
@Service
@RequiredArgsConstructor
public class QuestionPool {

    private static final Duration TTL = Duration.ofHours(1);
    private static final int ATTEMPTS = 3;

    private final QuestionBank bank;
    private final McqOptionSetRepository optionSets;
    private final TopicRepository topics;
    private final StringRedisTemplate redis;
    private final JsonMapper json;

    /** @param intensity where the question sits on the scale; the midpoint when it is unranked */
    public record Choice(BankQuestion question, McqOptionSet optionSet, int intensity) {
    }

    /** @param intensity null when unranked */
    record Candidate(UUID id, int version, Integer intensity) {
    }

    record Pool(IntensityScale scale, List<Candidate> candidates) {

        int intensity(Candidate candidate) {
            return candidate.intensity() == null ? scale.midpoint() : candidate.intensity();
        }
    }

    /**
     * @param from       the intensity to move from, or null to start at the midpoint
     * @param adjustment steps up or down, kept within the scale
     * @param recent     questions to avoid, newest first. A small pool repeats them, the newest last.
     */
    public Choice choose(Topic topic, Integer from, int adjustment, List<UUID> recent) {
        Pool pool = cached(topic).orElseGet(() -> build(topic));
        for (int attempt = 0; attempt < ATTEMPTS && !pool.candidates().isEmpty(); attempt++) {
            int start = from == null ? pool.scale().midpoint() : from;
            Candidate candidate = nearest(pool, pool.scale().clamp(start + adjustment), recent);
            Optional<Choice> choice = check(candidate, pool);
            if (choice.isPresent()) {
                return choice.get();
            }
            pool = build(topic);
        }
        throw new NotFoundException("No questions with answer options for " + topic.getSkill());
    }

    /** Forgets every topic's candidates, so new answer options count at once. */
    public void clear() {
        redis.delete(topics.findAll().stream().map(QuestionPool::key).toList());
    }

    private static Candidate nearest(Pool pool, int target, List<UUID> recent) {
        List<Candidate> candidates = without(pool.candidates(), recent);
        if (candidates.isEmpty()) {
            candidates = without(pool.candidates(), recent.subList(0, 1));
        }
        if (candidates.isEmpty()) {
            candidates = pool.candidates();
        }
        int distance = candidates.stream().mapToInt(c -> Math.abs(pool.intensity(c) - target)).min().orElseThrow();
        List<Candidate> nearest = candidates.stream()
                .filter(c -> Math.abs(pool.intensity(c) - target) == distance).toList();
        return nearest.get(ThreadLocalRandom.current().nextInt(nearest.size()));
    }

    private static List<Candidate> without(List<Candidate> candidates, List<UUID> ids) {
        HashSet<UUID> excluded = new HashSet<>(ids);
        return candidates.stream().filter(c -> !excluded.contains(c.id())).toList();
    }

    /** Empty when the question was retired or has a newer version since the candidates were read. */
    private Optional<Choice> check(Candidate candidate, Pool pool) {
        return bank.current(List.of(candidate.id())).stream()
                .filter(question -> question.isActive() && question.version() == candidate.version())
                .findFirst()
                .flatMap(question -> optionSets
                        .findFirstByQuestionIdAndQuestionVersionOrderByIdDesc(question.id(), question.version())
                        .map(options -> new Choice(question, options, pool.intensity(candidate))));
    }

    private Pool build(Topic topic) {
        Map<UUID, Integer> versions = bank.search(topic.getTagLabels(), topic.getTagMode());
        List<UUID> ready = new ArrayList<>();
        if (!versions.isEmpty()) {
            optionSets.findVersionsWithOptions().stream()
                    .filter(ref -> ref.version() == versions.getOrDefault(ref.questionId(), -1))
                    .forEach(ref -> ready.add(ref.questionId()));
        }
        IntensityScale scale = bank.currentScale();
        Pool pool = new Pool(scale, bank.current(ready).stream()
                .map(question -> new Candidate(question.id(), question.version(), question.intensityOn(scale)))
                .toList());
        if (pool.candidates().isEmpty()) {
            redis.delete(key(topic));
        } else {
            redis.opsForValue().set(key(topic), json.writeValueAsString(pool), TTL);
        }
        return pool;
    }

    private Optional<Pool> cached(Topic topic) {
        return Optional.ofNullable(redis.opsForValue().get(key(topic))).map(value -> json.readValue(value, Pool.class));
    }

    private static String key(Topic topic) {
        return "quiz:pool:" + topic.getId();
    }
}
