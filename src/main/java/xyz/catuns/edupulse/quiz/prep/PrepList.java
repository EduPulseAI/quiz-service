package xyz.catuns.edupulse.quiz.prep;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.UUID;

/**
 * The questions a student should prepare, in order. IMS works them out from the student's own Auth0 token, so
 * this service never names a candidate and learns nothing else about them.
 */
@Slf4j
@Component
public class PrepList {

    private final ImsClient ims;
    private final boolean configured;

    PrepList(ImsClient ims, @Value("${spring.http.serviceclient.ims.base-url:}") String baseUrl) {
        this.ims = ims;
        this.configured = StringUtils.hasText(baseUrl);
    }

    public List<UUID> of(Jwt token) {
        if ("auth-service".equals(token.getClaimAsString("iss"))) {
            // IMS knows candidates by their Auth0 account, and this token must not leave EduPulse
            throw problem(HttpStatus.FORBIDDEN, "Sign in with GitHub to use your prep list.", null);
        }
        if (!configured) {
            throw unavailable(null);
        }
        try {
            return ims.prep("Bearer " + token.getTokenValue()).questionIds();
        } catch (HttpClientErrorException.NotFound e) {
            throw problem(HttpStatus.FORBIDDEN, ("Your account is not linked to a prep list yet. "
                    + "Give your marketer this account ID: %s").formatted(token.getSubject()), e);
        } catch (RestClientException e) {
            log.error("Reading a prep list from IMS failed: {}", e.getMessage());
            throw unavailable(e);
        }
    }

    private static ErrorResponseException unavailable(Throwable cause) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Prep lists are not available right now. Try again later.", cause);
    }

    private static ErrorResponseException problem(HttpStatus status, String detail, Throwable cause) {
        return new ErrorResponseException(status, ProblemDetail.forStatusAndDetail(status, detail), cause);
    }
}
