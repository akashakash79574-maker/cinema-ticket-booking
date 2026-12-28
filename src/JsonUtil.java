import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal zero-dependency JSON serializer and parser for the BookMySeat API.
 */
public final class JsonUtil {
    private JsonUtil() {}

    public static String escape(String value) {
        if (value == null) return "";
        StringBuilder sb = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    public static String str(String value) {
        return value == null ? "null" : "\"" + escape(value) + "\"";
    }

    public static String stringArray(Collection<String> values) {
        StringBuilder sb = new StringBuilder("[");
        int i = 0;
        for (String v : values) {
            if (i++ > 0) sb.append(',');
            sb.append(str(v));
        }
        return sb.append(']').toString();
    }

    public static String errorJson(String message) {
        return "{\"error\":" + str(message) + "}";
    }

    public static String movieToJson(Movie m) {
        StringBuilder sb = new StringBuilder();
        sb.append('{')
          .append("\"id\":").append(str(m.getId())).append(',')
          .append("\"title\":").append(str(m.getTitle())).append(',')
          .append("\"tagline\":").append(str(m.getTagline())).append(',')
          .append("\"genres\":").append(stringArray(m.getGenres())).append(',')
          .append("\"languages\":").append(stringArray(m.getLanguages())).append(',')
          .append("\"formats\":").append(stringArray(m.getFormats())).append(',')
          .append("\"certificate\":").append(str(m.getCertificate())).append(',')
          .append("\"durationMinutes\":").append(m.getDurationMinutes()).append(',')
          .append("\"rating\":").append(m.getRating()).append(',')
          .append("\"votes\":").append(str(m.getVotes())).append(',')
          .append("\"releaseDate\":").append(str(m.getReleaseDate())).append(',')
          .append("\"synopsis\":").append(str(m.getSynopsis())).append(',')
          .append("\"accentColor\":").append(str(m.getAccentColor())).append(',')
          .append("\"secondaryColor\":").append(str(m.getSecondaryColor())).append(',')
          .append("\"recommended\":").append(m.isRecommended()).append(',')
          .append("\"premiere\":").append(m.isPremiere()).append(',')
          .append("\"cast\":[");
        appendPeople(sb, m.getCast());
        sb.append("],\"crew\":[");
        appendPeople(sb, m.getCrew());
        sb.append("]}");
        return sb.toString();
    }

    private static void appendPeople(StringBuilder sb, List<Movie.CastMember> people) {
        for (int i = 0; i < people.size(); i++) {
            Movie.CastMember p = people.get(i);
            if (i > 0) sb.append(',');
            sb.append('{')
              .append("\"name\":").append(str(p.name())).append(',')
              .append("\"role\":").append(str(p.role())).append(',')
              .append("\"color\":").append(str(p.color()))
              .append('}');
        }
    }

    public static String eventToJson(EventItem e) {
        return "{"
            + "\"id\":" + str(e.id()) + ","
            + "\"category\":" + str(e.category()) + ","
            + "\"title\":" + str(e.title()) + ","
            + "\"subtitle\":" + str(e.subtitle()) + ","
            + "\"venue\":" + str(e.venue()) + ","
            + "\"dateLabel\":" + str(e.dateLabel()) + ","
            + "\"time\":" + str(e.time()) + ","
            + "\"language\":" + str(e.language()) + ","
            + "\"price\":" + e.price() + ","
            + "\"accentColor\":" + str(e.accentColor()) + ","
            + "\"secondaryColor\":" + str(e.secondaryColor()) + ","
            + "\"badge\":" + str(e.badge())
            + "}";
    }

    public static String bookingToJson(Booking b) {
        StringBuilder snacksJson = new StringBuilder("[");
        List<Booking.SnackLine> snacks = b.getSnacks();
        for (int i = 0; i < snacks.size(); i++) {
            Booking.SnackLine s = snacks.get(i);
            if (i > 0) snacksJson.append(',');
            snacksJson.append('{')
                      .append("\"id\":").append(str(s.id())).append(',')
                      .append("\"name\":").append(str(s.name())).append(',')
                      .append("\"quantity\":").append(s.quantity()).append(',')
                      .append("\"unitPrice\":").append(s.unitPrice()).append(',')
                      .append("\"lineTotal\":").append(s.lineTotal())
                      .append('}');
        }
        snacksJson.append(']');

        return "{"
            + "\"bookingId\":" + str(b.getBookingId()) + ","
            + "\"type\":" + str(b.getType()) + ","
            + "\"showId\":" + str(b.getShowId()) + ","
            + "\"itemId\":" + str(b.getItemId()) + ","
            + "\"title\":" + str(b.getTitle()) + ","
            + "\"city\":" + str(b.getCity()) + ","
            + "\"venue\":" + str(b.getVenue()) + ","
            + "\"dateLabel\":" + str(b.getDateLabel()) + ","
            + "\"time\":" + str(b.getTime()) + ","
            + "\"format\":" + str(b.getFormat()) + ","
            + "\"language\":" + str(b.getLanguage()) + ","
            + "\"customerName\":" + str(b.getCustomerName()) + ","
            + "\"customerEmail\":" + str(b.getCustomerEmail()) + ","
            + "\"customerPhone\":" + str(b.getCustomerPhone()) + ","
            + "\"paymentMethod\":" + str(b.getPaymentMethod()) + ","
            + "\"seats\":" + stringArray(b.getSeats()) + ","
            + "\"snacks\":" + snacksJson + ","
            + "\"ticketSubtotal\":" + b.getTicketSubtotal() + ","
            + "\"snackTotal\":" + b.getSnackTotal() + ","
            + "\"convenienceFee\":" + b.getConvenienceFee() + ","
            + "\"gstAmount\":" + b.getGstAmount() + ","
            + "\"promoCode\":" + str(b.getPromoCode()) + ","
            + "\"discountAmount\":" + b.getDiscountAmount() + ","
            + "\"totalAmount\":" + b.getTotalAmount() + ","
            + "\"bookedAt\":" + str(b.getBookedAt()) + ","
            + "\"accentColor\":" + str(b.getAccentColor()) + ","
            + "\"secondaryColor\":" + str(b.getSecondaryColor())
            + "}";
    }

    public static Map<String, Object> parseObject(String json) {
        if (json == null || json.isBlank()) throw new IllegalArgumentException("Empty request body");
        return new Parser(json.trim()).readObject();
    }

    private static final class Parser {
        private final String s;
        private int pos;

        Parser(String s) {
            this.s = s;
        }

        void skipWs() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++;
        }

        char peek() {
            skipWs();
            return pos < s.length() ? s.charAt(pos) : '\0';
        }

        Map<String, Object> readObject() {
            Map<String, Object> map = new LinkedHashMap<>();
            if (peek() != '{') throw new IllegalArgumentException("Expected '{'");
            pos++;
            if (peek() == '}') {
                pos++;
                return map;
            }
            while (true) {
                String key = readString();
                if (peek() != ':') throw new IllegalArgumentException("Expected ':' after key " + key);
                pos++;
                map.put(key, readValue());
                char next = peek();
                if (next == ',') {
                    pos++;
                } else if (next == '}') {
                    pos++;
                    break;
                } else {
                    throw new IllegalArgumentException("Expected ',' or '}' in JSON object");
                }
            }
            return map;
        }

        Object readValue() {
            char c = peek();
            if (c == '"') return readString();
            if (c == '[') return readArray();
            if (c == '{') return readObject();
            if (c == 't' && s.startsWith("true", pos)) { pos += 4; return Boolean.TRUE; }
            if (c == 'f' && s.startsWith("false", pos)) { pos += 5; return Boolean.FALSE; }
            if (c == 'n' && s.startsWith("null", pos)) { pos += 4; return null; }
            return readNumber();
        }

        List<Object> readArray() {
            List<Object> list = new ArrayList<>();
            pos++;
            if (peek() == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(readValue());
                char next = peek();
                if (next == ',') {
                    pos++;
                } else if (next == ']') {
                    pos++;
                    break;
                } else {
                    throw new IllegalArgumentException("Expected ',' or ']' in JSON array");
                }
            }
            return list;
        }

        String readString() {
            if (peek() != '"') throw new IllegalArgumentException("Expected '\"'");
            pos++;
            StringBuilder sb = new StringBuilder();
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\' && pos < s.length()) {
                    char esc = s.charAt(pos++);
                    switch (esc) {
                        case '"' -> sb.append('"');
                        case '\\' -> sb.append('\\');
                        case '/' -> sb.append('/');
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 <= s.length()) {
                                sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                                pos += 4;
                            }
                        }
                        default -> sb.append(esc);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated string literal");
        }

        String readNumber() {
            int start = pos;
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (Character.isDigit(c) || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') {
                    pos++;
                } else {
                    break;
                }
            }
            if (start == pos) throw new IllegalArgumentException("Unexpected token at position " + pos);
            return s.substring(start, pos);
        }
    }
}
