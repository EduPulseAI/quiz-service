package xyz.catuns.edupulse.quiz.bank;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** The bank did not answer, or refused this service. The student can only try again later. */
public class QuestionBankUnavailableException extends ErrorResponseException {

    public QuestionBankUnavailableException(Throwable cause) {
        super(HttpStatus.SERVICE_UNAVAILABLE, cause);
        setDetail("Questions are not available right now. Try again later.");
    }
}
