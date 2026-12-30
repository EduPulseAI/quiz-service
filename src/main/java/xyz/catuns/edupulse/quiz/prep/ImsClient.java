package xyz.catuns.edupulse.quiz.prep;

import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.service.annotation.GetExchange;

import java.util.List;
import java.util.UUID;

/** The one IMS endpoint open to EduPulse. Use {@link PrepList}. */
interface ImsClient {

    /** Question IDs only. Nothing about clients may ever be added here. */
    record Prep(List<UUID> questionIds) {
    }

    @GetExchange("/edupulse/prep")
    Prep prep(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization);
}
