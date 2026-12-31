package xyz.catuns.edupulse.quiz;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

/** The question bank's read endpoints, as its docs/schemas/rest-api-reference.md describes them. */
class FakeBank {

    record Question(List<String> bodies, List<String> tags, Integer intensity, boolean active) {
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    final Map<UUID, Question> questions = Collections.synchronizedMap(new LinkedHashMap<>());
    /** Path and Authorization header of each request. */
    final List<String[]> requests = Collections.synchronizedList(new ArrayList<>());
    volatile boolean down;

    private final HttpServer server;

    FakeBank() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/api/v1/", this::handle);
        server.start();
    }

    String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    void reset() {
        questions.clear();
        requests.clear();
        down = false;
    }

    UUID add(Integer intensity, String... tags) {
        UUID id = UUID.randomUUID();
        questions.put(id, new Question(List.of("Question " + id), List.of(tags), intensity, true));
        return id;
    }

    void edit(UUID id, String body) {
        questions.computeIfPresent(id, (key, q) -> {
            List<String> bodies = new ArrayList<>(q.bodies());
            bodies.add(body);
            return new Question(bodies, q.tags(), q.intensity(), q.active());
        });
    }

    void retire(UUID id) {
        questions.computeIfPresent(id, (key, q) -> new Question(q.bodies(), q.tags(), q.intensity(), false));
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath().substring("/api/v1/".length());
        requests.add(new String[]{path, exchange.getRequestHeaders().getFirst("Authorization")});
        Map<String, String> query = new HashMap<>();
        if (exchange.getRequestURI().getRawQuery() != null) {
            for (String pair : exchange.getRequestURI().getRawQuery().split("&")) {
                String[] parts = pair.split("=", 2);
                query.put(parts[0], URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
            }
        }
        Object answer = down ? null : switch (path) {
            case "questions" -> search(query);
            case "questions:batch-get" -> batch(JSON.readTree(exchange.getRequestBody()));
            case "intensity-scales/current" -> Map.of("scaleVersion", 1, "minValue", 1, "maxValue", 5, "labels", Map.of());
            default -> one(UUID.fromString(path.substring("questions/".length())), Integer.parseInt(query.get("version")));
        };
        byte[] body = JSON.writeValueAsBytes(answer == null ? Map.of("code", "ERROR") : answer);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(down ? 503 : answer == null ? 404 : 200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private Object search(Map<String, String> query) {
        TreeSet<String> wanted = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (query.containsKey("tags")) {
            wanted.addAll(List.of(query.get("tags").split(",")));
        }
        String text = query.getOrDefault("q", "").toLowerCase();
        boolean all = query.get("tagMode").equals("all");
        int size = Integer.parseInt(query.get("size"));
        List<Map<String, Object>> hits = new ArrayList<>();
        questions.forEach((id, q) -> {
            long matched = q.tags().stream().filter(wanted::contains).count();
            if (q.active() && q.bodies().getLast().toLowerCase().contains(text)
                    && (wanted.isEmpty() || all ? matched == wanted.size() : matched > 0)) {
                hits.add(view(id, q, q.bodies().size(), false));
            }
        });
        return Map.of("items", hits.stream().skip((long) Integer.parseInt(query.get("page")) * size).limit(size).toList(),
                "total", hits.size());
    }

    private Object batch(JsonNode request) {
        List<Object> items = new ArrayList<>();
        if (request.get("ids").size() > 200) {
            return null;
        }
        request.get("ids").forEach(node -> {
            UUID id = UUID.fromString(node.asString());
            Question q = questions.get(id);
            if (q != null) {
                items.add(view(id, q, q.bodies().size(), true));
            }
        });
        return Map.of("items", items, "missing", List.of());
    }

    private Object one(UUID id, int version) {
        Question q = questions.get(id);
        return q == null || version > q.bodies().size() ? null : view(id, q, version, true);
    }

    private static Map<String, Object> view(UUID id, Question q, int version, boolean intensity) {
        Map<String, Object> view = new HashMap<>(Map.of("id", id, "version", version,
                "body", q.bodies().get(version - 1), "tags", q.tags(), "isActive", q.active()));
        if (intensity) {
            view.put("intensity", q.intensity() == null ? null : Map.of("questionVersion", version,
                    "value", q.intensity(), "scaleVersion", 1, "source", "MANUAL"));
        }
        return view;
    }
}
