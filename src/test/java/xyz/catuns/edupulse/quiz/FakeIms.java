package xyz.catuns.edupulse.quiz;

import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** {@code GET /edupulse/prep}, as docs/api-reference.md in the IMS repository describes it. */
class FakeIms {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** By Auth0 subject. Someone without a list is not linked. */
    final Map<String, List<UUID>> lists = new ConcurrentHashMap<>();
    /** Path and Authorization header of each request. */
    final List<String[]> requests = Collections.synchronizedList(new ArrayList<>());
    /** Answers every request with this status when not 0. */
    volatile int failure;

    private final HttpServer server;

    FakeIms() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/", this::handle);
        server.start();
    }

    String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    void reset() {
        lists.clear();
        requests.clear();
        failure = 0;
    }

    private void handle(HttpExchange exchange) throws IOException {
        String authorization = exchange.getRequestHeaders().getFirst("Authorization");
        requests.add(new String[]{exchange.getRequestURI().toString(), authorization});
        List<UUID> list;
        try {
            list = lists.get(SignedJWT.parse(authorization.substring("Bearer ".length())).getJWTClaimsSet().getSubject());
        } catch (ParseException e) {
            throw new IOException(e);
        }
        byte[] body = JSON.writeValueAsBytes(list == null ? Map.of() : Map.of("questionIds", list));
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(failure != 0 ? failure : list == null ? 404 : 200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }
}
