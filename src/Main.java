import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * Entry point for the BookMySeat (BookMyShow-style) Java Ticket Booking System.
 */
public class Main {
    private static final int DEFAULT_PORT = 8080;
    private static final CinemaStore STORE = new CinemaStore();
    private static final SeatHoldStore HOLD_STORE = new SeatHoldStore();
    private static Path publicDir;

    public static void main(String[] args) throws IOException {
        int port = DEFAULT_PORT;
        String envPort = System.getenv("PORT");
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {
                System.err.println("Invalid port '" + args[0] + "', using default " + DEFAULT_PORT);
            }
        } else if (envPort != null && !envPort.isBlank()) {
            try {
                port = Integer.parseInt(envPort.trim());
            } catch (NumberFormatException ignored) {
                System.err.println("Invalid PORT env '" + envPort + "', using default " + DEFAULT_PORT);
            }
        }

        publicDir = resolvePublicDir();
        if (!Files.isDirectory(publicDir)) {
            System.err.println("Could not locate 'public' directory at: " + publicDir.toAbsolutePath());
            System.exit(1);
        }

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/catalog", Main::handleCatalog);
        server.createContext("/api/movies/", Main::handleMovieShowtimes);
        server.createContext("/api/shows/", Main::handleShowSeats);
        server.createContext("/api/bookings", Main::handleBookings);
        server.createContext("/api/bookings/", Main::handleBookingById);
        server.createContext("/api/event-bookings", Main::handleEventBooking);
        server.createContext("/api/hold/", Main::handleHoldApi);
        server.createContext("/", Main::handleStatic);
        server.setExecutor(Executors.newFixedThreadPool(10));
        server.start();

        System.out.println("===================================================");
        System.out.println("  BookMySeat - BookMyShow-Style Ticket App (Java)");
        System.out.println("  Static files : " + publicDir.toAbsolutePath());
        System.out.println("  Server URL   : http://localhost:" + port);
        System.out.println("  Press Ctrl+C to stop the server.");
        System.out.println("===================================================");
    }

    private static Path resolvePublicDir() {
        Path direct = Path.of("public");
        if (Files.isDirectory(direct)) return direct;
        Path parent = Path.of("..", "public");
        if (Files.isDirectory(parent)) return parent;
        return direct;
    }

    private static void handleCatalog(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
            return;
        }
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"cities\":").append(JsonUtil.stringArray(CinemaStore.CITIES)).append(',');

        sb.append("\"dates\":[");
        for (int i = 0; i < CinemaStore.DATES.size(); i++) {
            CinemaStore.DateOption d = CinemaStore.DATES.get(i);
            if (i > 0) sb.append(',');
            sb.append('{')
              .append("\"key\":").append(JsonUtil.str(d.key())).append(',')
              .append("\"dow\":").append(JsonUtil.str(d.dow())).append(',')
              .append("\"day\":").append(JsonUtil.str(d.day())).append(',')
              .append("\"month\":").append(JsonUtil.str(d.month())).append(',')
              .append("\"label\":").append(JsonUtil.str(d.label()))
              .append('}');
        }
        sb.append("],\"movies\":[");
        List<Movie> movies = STORE.getMovies();
        for (int i = 0; i < movies.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(JsonUtil.movieToJson(movies.get(i)));
        }
        sb.append("],\"events\":[");
        List<EventItem> events = STORE.getEvents();
        for (int i = 0; i < events.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(JsonUtil.eventToJson(events.get(i)));
        }
        sb.append("],\"snacks\":[");
        for (int i = 0; i < CinemaStore.SNACK_MENU.size(); i++) {
            CinemaStore.SnackOption sn = CinemaStore.SNACK_MENU.get(i);
            if (i > 0) sb.append(',');
            sb.append('{')
              .append("\"id\":").append(JsonUtil.str(sn.id())).append(',')
              .append("\"name\":").append(JsonUtil.str(sn.name())).append(',')
              .append("\"category\":").append(JsonUtil.str(sn.category())).append(',')
              .append("\"description\":").append(JsonUtil.str(sn.description())).append(',')
              .append("\"price\":").append(sn.price())
              .append('}');
        }
        sb.append("],\"offers\":[");
        for (int i = 0; i < CinemaStore.OFFERS.size(); i++) {
            CinemaStore.PromoOffer of = CinemaStore.OFFERS.get(i);
            if (i > 0) sb.append(',');
            sb.append('{')
              .append("\"code\":").append(JsonUtil.str(of.code())).append(',')
              .append("\"title\":").append(JsonUtil.str(of.title())).append(',')
              .append("\"description\":").append(JsonUtil.str(of.description())).append(',')
              .append("\"type\":").append(JsonUtil.str(of.type())).append(',')
              .append("\"value\":").append(of.value()).append(',')
              .append("\"minOrder\":").append(of.minOrder())
              .append('}');
        }
        sb.append("],\"baseFeePerSeat\":").append(CinemaStore.BASE_CONVENIENCE_FEE_PER_SEAT)
          .append(",\"gstRate\":").append(CinemaStore.GST_RATE)
          .append('}');
        sendJson(exchange, 200, sb.toString());
    }

    private static void handleMovieShowtimes(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
            return;
        }
        String path = exchange.getRequestURI().getPath();
        String prefix = "/api/movies/";
        String suffix = "/showtimes";
        if (!path.startsWith(prefix) || !path.endsWith(suffix)) {
            sendJson(exchange, 404, JsonUtil.errorJson("Not found"));
            return;
        }
        String movieId = URLDecoder.decode(path.substring(prefix.length(), path.length() - suffix.length()), StandardCharsets.UTF_8);
        Movie movie = STORE.findMovie(movieId);
        if (movie == null) {
            sendJson(exchange, 404, JsonUtil.errorJson("Movie not found"));
            return;
        }

        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        String city = query.getOrDefault("city", "Bengaluru");
        String dateKey = query.getOrDefault("date", CinemaStore.DATES.get(0).key());

        List<CinemaStore.Theatre> theatres = STORE.getTheatres(city);
        List<CinemaStore.ShowSlot> slots = STORE.getShowSlots(movieId, city, dateKey);

        Map<String, List<CinemaStore.ShowSlot>> grouped = new LinkedHashMap<>();
        for (CinemaStore.Theatre t : theatres) grouped.put(t.id(), new ArrayList<>());
        for (CinemaStore.ShowSlot s : slots) {
            grouped.computeIfAbsent(s.theatreId(), k -> new ArrayList<>()).add(s);
        }

        StringBuilder sb = new StringBuilder("{");
        sb.append("\"movieId\":").append(JsonUtil.str(movieId)).append(',')
          .append("\"city\":").append(JsonUtil.str(city)).append(',')
          .append("\"date\":").append(JsonUtil.str(dateKey)).append(',')
          .append("\"theatres\":[");

        int tIdx = 0;
        for (CinemaStore.Theatre t : theatres) {
            List<CinemaStore.ShowSlot> tSlots = grouped.getOrDefault(t.id(), List.of());
            if (tSlots.isEmpty()) continue;
            if (tIdx++ > 0) sb.append(',');
            sb.append('{')
              .append("\"id\":").append(JsonUtil.str(t.id())).append(',')
              .append("\"name\":").append(JsonUtil.str(t.name())).append(',')
              .append("\"area\":").append(JsonUtil.str(t.area())).append(',')
              .append("\"cancellable\":").append(t.cancellable()).append(',')
              .append("\"amenities\":").append(JsonUtil.stringArray(t.amenities())).append(',')
              .append("\"shows\":[");
            for (int sIdx = 0; sIdx < tSlots.size(); sIdx++) {
                CinemaStore.ShowSlot s = tSlots.get(sIdx);
                if (sIdx > 0) sb.append(',');
                sb.append('{')
                  .append("\"showId\":").append(JsonUtil.str(s.showId())).append(',')
                  .append("\"time\":").append(JsonUtil.str(s.time())).append(',')
                  .append("\"format\":").append(JsonUtil.str(s.format())).append(',')
                  .append("\"language\":").append(JsonUtil.str(s.language())).append(',')
                  .append("\"screen\":").append(JsonUtil.str(s.screen())).append(',')
                  .append("\"status\":").append(JsonUtil.str(STORE.getAvailabilityStatus(s.showId()))).append(',')
                  .append("\"availableCount\":").append(STORE.getAvailableCount(s.showId()))
                  .append('}');
            }
            sb.append("]}");
        }
        sb.append("]}");
        sendJson(exchange, 200, sb.toString());
    }

    private static void handleShowSeats(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
            return;
        }
        String path = exchange.getRequestURI().getPath();
        String prefix = "/api/shows/";
        String suffix = "/seats";
        if (!path.startsWith(prefix) || !path.endsWith(suffix)) {
            sendJson(exchange, 404, JsonUtil.errorJson("Not found"));
            return;
        }
        String showId = URLDecoder.decode(path.substring(prefix.length(), path.length() - suffix.length()), StandardCharsets.UTF_8);
        List<String> occupied = STORE.getOccupiedSeats(showId);
        if (occupied == null) {
            sendJson(exchange, 404, JsonUtil.errorJson("Showtime not found"));
            return;
        }
        CinemaStore.ShowSlot slot = STORE.findShow(showId);

        StringBuilder sb = new StringBuilder("{");
        sb.append("\"showId\":").append(JsonUtil.str(showId)).append(',')
          .append("\"theatreName\":").append(JsonUtil.str(slot.theatreName())).append(',')
          .append("\"screen\":").append(JsonUtil.str(slot.screen())).append(',')
          .append("\"dateLabel\":").append(JsonUtil.str(slot.dateLabel())).append(',')
          .append("\"time\":").append(JsonUtil.str(slot.time())).append(',')
          .append("\"format\":").append(JsonUtil.str(slot.format())).append(',')
          .append("\"occupiedSeats\":").append(JsonUtil.stringArray(occupied)).append(',')
          .append("\"tiers\":[");
        for (int i = 0; i < CinemaStore.SEAT_TIERS.size(); i++) {
            CinemaStore.SeatTier tier = CinemaStore.SEAT_TIERS.get(i);
            if (i > 0) sb.append(',');
            sb.append('{')
              .append("\"name\":").append(JsonUtil.str(tier.name())).append(',')
              .append("\"price\":").append(tier.price()).append(',')
              .append("\"rows\":").append(JsonUtil.stringArray(tier.rows())).append(',')
              .append("\"seatsPerRow\":").append(tier.seatsPerRow())
              .append('}');
        }
        sb.append("]}");
        sendJson(exchange, 200, sb.toString());
    }

    private static void handleBookings(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        if ("GET".equalsIgnoreCase(method)) {
            StringBuilder sb = new StringBuilder("[");
            List<Booking> bookings = STORE.getBookings();
            for (int i = 0; i < bookings.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(JsonUtil.bookingToJson(bookings.get(i)));
            }
            sb.append(']');
            sendJson(exchange, 200, sb.toString());
            return;
        }

        if ("POST".equalsIgnoreCase(method)) {
            try {
                Map<String, Object> payload = JsonUtil.parseObject(readBody(exchange));
                String showId = getString(payload, "showId");
                String language = getString(payload, "language");
                String promoCode = getString(payload, "promoCode");
                String paymentMethod = getString(payload, "paymentMethod");
                String customerName = getString(payload, "customerName");
                String customerEmail = getString(payload, "customerEmail");
                String customerPhone = getString(payload, "customerPhone");

                List<String> seats = new ArrayList<>();
                if (payload.get("seats") instanceof List<?> list) {
                    for (Object o : list) if (o != null) seats.add(o.toString());
                }

                Map<String, Integer> snackQty = new LinkedHashMap<>();
                if (payload.get("snacks") instanceof Map<?, ?> map) {
                    for (Map.Entry<?, ?> e : map.entrySet()) {
                        if (e.getKey() != null && e.getValue() != null) {
                            snackQty.put(e.getKey().toString(), Integer.parseInt(e.getValue().toString()));
                        }
                    }
                }

                Booking created = STORE.createMovieBooking(
                        showId, language, seats, snackQty, promoCode, paymentMethod,
                        customerName, customerEmail, customerPhone
                );
                sendJson(exchange, 201, JsonUtil.bookingToJson(created));
            } catch (IllegalArgumentException e) {
                sendJson(exchange, 400, JsonUtil.errorJson(e.getMessage()));
            } catch (IllegalStateException e) {
                sendJson(exchange, 409, JsonUtil.errorJson(e.getMessage()));
            } catch (Exception e) {
                sendJson(exchange, 500, JsonUtil.errorJson("Unable to process booking."));
            }
            return;
        }

        sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
    }

    private static void handleEventBooking(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
            return;
        }
        try {
            Map<String, Object> payload = JsonUtil.parseObject(readBody(exchange));
            String eventId = getString(payload, "eventId");
            int qty = Integer.parseInt(getString(payload, "quantity") == null ? "1" : getString(payload, "quantity"));
            Booking created = STORE.createEventBooking(
                    eventId,
                    qty,
                    getString(payload, "promoCode"),
                    getString(payload, "paymentMethod"),
                    getString(payload, "customerName"),
                    getString(payload, "customerEmail"),
                    getString(payload, "customerPhone"),
                    getString(payload, "city")
            );
            sendJson(exchange, 201, JsonUtil.bookingToJson(created));
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, JsonUtil.errorJson(e.getMessage()));
        } catch (Exception e) {
            sendJson(exchange, 500, JsonUtil.errorJson("Unable to book event pass."));
        }
    }

    private static void handleBookingById(HttpExchange exchange) throws IOException {
        if (!"DELETE".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
            return;
        }
        String path = exchange.getRequestURI().getPath();
        String bookingId = URLDecoder.decode(path.substring("/api/bookings/".length()), StandardCharsets.UTF_8);
        boolean deleted = STORE.cancelBooking(bookingId);
        if (!deleted) {
            sendJson(exchange, 404, JsonUtil.errorJson("Booking not found"));
            return;
        }
        sendJson(exchange, 200, "{\"status\":\"cancelled\",\"bookingId\":" + JsonUtil.str(bookingId) + "}");
    }

    private static void handleHoldApi(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        String sub = path.substring("/api/hold/".length());

        try {
            if ("GET".equalsIgnoreCase(method) && "state".equals(sub)) {
                sendJson(exchange, 200, HOLD_STORE.toStateJson());
                return;
            }
            if (!"POST".equalsIgnoreCase(method)) {
                sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
                return;
            }

            String rawBody = readBody(exchange);
            Map<String, Object> body = rawBody.isBlank() ? Map.of() : JsonUtil.parseObject(rawBody);

            switch (sub) {
                case "click" -> {
                    SeatHoldStore.ActionResult res = HOLD_STORE.clickSeat(getString(body, "userId"), getString(body, "seatId"));
                    sendHoldResult(exchange, res);
                }
                case "release" -> sendHoldResult(exchange, HOLD_STORE.releaseAll(getString(body, "userId")));
                case "confirm" -> sendHoldResult(exchange, HOLD_STORE.confirmBooking(getString(body, "userId")));
                case "race" -> sendHoldResult(exchange, HOLD_STORE.simulateRace(getString(body, "seatId")));
                case "expire" -> sendHoldResult(exchange, HOLD_STORE.expireAllNow());
                case "speed" -> {
                    int speed = Integer.parseInt(getString(body, "speed") == null ? "1" : getString(body, "speed"));
                    HOLD_STORE.setSpeed(speed);
                    sendJson(exchange, 200, HOLD_STORE.toStateJson());
                }
                case "reset" -> {
                    HOLD_STORE.reset();
                    sendJson(exchange, 200, HOLD_STORE.toStateJson());
                }
                case "clear-log" -> {
                    HOLD_STORE.clearLogs();
                    sendJson(exchange, 200, HOLD_STORE.toStateJson());
                }
                default -> sendJson(exchange, 404, JsonUtil.errorJson("Unknown hold endpoint"));
            }
        } catch (Exception e) {
            sendJson(exchange, 400, JsonUtil.errorJson("Invalid hold request: " + e.getMessage()));
        }
    }

    private static void sendHoldResult(HttpExchange exchange, SeatHoldStore.ActionResult res) throws IOException {
        String json = "{"
                + "\"ok\":" + res.ok() + ","
                + "\"action\":" + JsonUtil.str(res.action()) + ","
                + "\"message\":" + JsonUtil.str(res.message()) + ","
                + "\"state\":" + res.stateJson()
                + "}";
        sendJson(exchange, res.httpStatus(), json);
    }

    private static void handleStatic(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        if (!"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method)) {
            sendText(exchange, 405, "text/plain; charset=utf-8", "Method Not Allowed");
            return;
        }

        String rawPath = exchange.getRequestURI().getPath();
        if (rawPath == null || rawPath.isEmpty() || "/".equals(rawPath)) {
            rawPath = "/seat-hold-demo.html";
        } else if ("/bookmyseat".equals(rawPath)) {
            rawPath = "/index.html";
        }
        rawPath = URLDecoder.decode(rawPath, StandardCharsets.UTF_8);

        Path resolved = publicDir.resolve(rawPath.substring(1)).normalize().toAbsolutePath();
        Path root = publicDir.toAbsolutePath().normalize();

        if (!resolved.startsWith(root) || !Files.isRegularFile(resolved)) {
            if (!rawPath.contains(".")) {
                resolved = root.resolve("index.html");
            } else {
                sendText(exchange, 404, "text/plain; charset=utf-8", "Not Found");
                return;
            }
        }

        byte[] bytes = Files.readAllBytes(resolved);
        exchange.getResponseHeaders().set("Content-Type", contentType(resolved.getFileName().toString()));
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        if ("HEAD".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
            return;
        }
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> map = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) return map;
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                String k = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
                map.put(k, v);
            }
        }
        return map;
    }

    private static String getString(Map<String, Object> map, String key) {
        Object val = map.get(key);
        return val == null ? null : val.toString();
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        sendText(exchange, status, "application/json; charset=utf-8", json);
    }

    private static void sendText(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String contentType(String fileName) {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".html")) return "text/html; charset=utf-8";
        if (lower.endsWith(".css")) return "text/css; charset=utf-8";
        if (lower.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (lower.endsWith(".json")) return "application/json; charset=utf-8";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".ico")) return "image/x-icon";
        return "application/octet-stream";
    }
}
