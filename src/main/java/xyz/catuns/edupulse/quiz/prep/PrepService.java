package xyz.catuns.edupulse.quiz.prep;

import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import xyz.catuns.edupulse.common.messaging.events.session.SessionEventType;
import xyz.catuns.edupulse.quiz.bank.BankQuestion;
import xyz.catuns.edupulse.quiz.bank.QuestionBank;
import xyz.catuns.edupulse.quiz.domain.dto.prep.RatePrepQuestionRequest;
import xyz.catuns.edupulse.quiz.domain.dto.question.QuizQuestion;
import xyz.catuns.edupulse.quiz.domain.entity.QuestionResponse;
import xyz.catuns.edupulse.quiz.domain.entity.Session;
import xyz.catuns.edupulse.quiz.domain.entity.SessionMode;
import xyz.catuns.edupulse.quiz.domain.repository.QuestionResponseRepository;
import xyz.catuns.edupulse.quiz.domain.repository.SessionRepository;
import xyz.catuns.spring.base.exception.controller.BadRequestException;
import xyz.catuns.spring.base.exception.controller.ConflictException;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Prep review: the student goes through their own prep list in order and rates each question. */
@Service
@RequiredArgsConstructor
public class PrepService {

    private final PrepList prepList;
    private final QuestionBank bank;
    private final SessionRepository sessions;
    private final QuestionResponseRepository responses;

    /**
     * Moves the session to the next question of the list that it has not rated, and saves it. Skipped questions
     * come back after the last one. Empty, with nothing saved, when none is left.
     */
    public Optional<QuizQuestion> askNext(Session session, Jwt token) {
        List<UUID> list = prepList.of(token);
        Set<UUID> rated = session.getId() == null ? Set.of() : responses.findQuestionIdsBySessionId(session.getId());
        int first = list.indexOf(session.getCurrentQuestionId()) + 1; // 0 when it is not on the list
        for (int i = 0; i < list.size(); i++) {
            UUID id = list.get((first + i) % list.size());
            if (rated.contains(id)) {
                continue;
            }
            Optional<BankQuestion> question = bank.current(List.of(id)).stream().filter(BankQuestion::isActive).findFirst();
            if (question.isPresent()) {
                session.askOpen(question.get());
                sessions.save(session);
                return question.map(QuizQuestion::open);
            }
        }
        return Optional.empty();
    }

    /** Records the student's rating of the question the session is on. */
    public void rate(UUID studentId, RatePrepQuestionRequest request) {
        Session session = sessions.findByIdAndStudentId(request.sessionId(), studentId)
                .orElseThrow(() -> new NotFoundException("No session with id"));
        if (session.getMode() != SessionMode.PREP) {
            throw new BadRequestException("Only prep questions are rated. Submit an answer instead.");
        }
        if (session.getStatus() == SessionEventType.COMPLETED) {
            throw new ConflictException("This session is completed. Start a new one.");
        }
        if (!request.questionId().equals(session.getCurrentQuestionId())) {
            throw new ConflictException("The session is on another question");
        }
        responses.save(QuestionResponse.rating(session, request.rating()));
    }
}
