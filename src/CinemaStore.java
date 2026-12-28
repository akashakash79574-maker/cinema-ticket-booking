import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Thread-safe in-memory data store powering the BookMySeat (BookMyShow-style) platform.
 */
public class CinemaStore {
    public record Theatre(String id, String name, String area, boolean cancellable, List<String> amenities) {}
    public record ShowSlot(
            String showId,
            String movieId,
            String city,
            String theatreId,
            String theatreName,
            String dateKey,
            String dateLabel,
            String time,
            String format,
            String language,
            String screen
    ) {}
    public record DateOption(String key, String dow, String day, String month, String label) {}
    public record SnackOption(String id, String name, String category, String description, int price) {}
    public record PromoOffer(String code, String title, String description, String type, int value, int minOrder) {}
    public record SeatTier(String name, int price, List<String> rows, int seatsPerRow) {}

    public static final int BASE_CONVENIENCE_FEE_PER_SEAT = 30;
    public static final double GST_RATE = 0.18;

    public static final List<String> CITIES = List.of(
            "Bengaluru", "Mumbai", "Delhi-NCR", "Hyderabad", "Chennai", "Pune", "Kolkata", "Kochi", "Ahmedabad"
    );

    public static final List<DateOption> DATES = List.of(
            new DateOption("2026-12-28", "MON", "28", "DEC", "Mon, 28 Dec"),
            new DateOption("2026-12-29", "TUE", "29", "DEC", "Tue, 29 Dec"),
            new DateOption("2026-12-30", "WED", "30", "DEC", "Wed, 30 Dec"),
            new DateOption("2026-12-31", "THU", "31", "DEC", "Thu, 31 Dec")
    );

    public static final List<SeatTier> SEAT_TIERS = List.of(
            new SeatTier("RECLINER", 490, List.of("A", "B"), 8),
            new SeatTier("PRIME", 280, List.of("C", "D", "E", "F"), 12),
            new SeatTier("CLASSIC", 180, List.of("G", "H", "I"), 12)
    );

    public static final List<SnackOption> SNACK_MENU = List.of(
            new SnackOption("combo-duo", "Large Caramel Popcorn + 2 Coke", "Combos", "Serves 2 • 240g Popcorn + 2× 550ml", 490),
            new SnackOption("combo-solo", "Regular Salted Popcorn + Coke", "Combos", "Serves 1 • 120g Popcorn + 400ml", 290),
            new SnackOption("pop-cheese", "Cheese Burst Popcorn (Large)", "Popcorn", "Freshly popped & dusted • 220g", 260),
            new SnackOption("pop-salted", "Classic Salted Popcorn (Medium)", "Popcorn", "Light buttery crunch • 140g", 210),
            new SnackOption("nachos", "Loaded Cheese Nachos + Salsa", "Snacks", "Crispy corn chips with jalapeno dip", 240),
            new SnackOption("samosa", "Crispy Cocktail Samosas (4 pcs)", "Snacks", "Served hot with mint chutney", 190),
            new SnackOption("coke", "Chilled Coca-Cola (550ml)", "Beverages", "Ice-cold fountain beverage", 140),
            new SnackOption("coldbrew", "Iced Hazelnut Cold Brew", "Beverages", "Slow-steeped craft coffee • 350ml", 195)
    );

    public static final List<PromoOffer> OFFERS = List.of(
            new PromoOffer("BMS150", "Flat ₹150 OFF", "Valid on minimum booking of ₹500", "FLAT", 150, 500),
            new PromoOffer("FIRST100", "Flat ₹100 OFF", "First ticket discount on orders ₹300+", "FLAT", 100, 300),
            new PromoOffer("WEEKEND20", "20% Instant OFF", "Save up to ₹250 on orders ₹600+", "PERCENT", 20, 600)
    );

    private static final DateTimeFormatter TS_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    private final Map<String, SnackOption> snackById = new LinkedHashMap<>();
    private final Map<String, PromoOffer> offerByCode = new LinkedHashMap<>();
    private final List<Movie> movies = new ArrayList<>();
    private final Map<String, Movie> movieById = new LinkedHashMap<>();
    private final List<EventItem> events = new ArrayList<>();
    private final Map<String, EventItem> eventById = new LinkedHashMap<>();
    private final Map<String, List<Theatre>> theatresByCity = new LinkedHashMap<>();
    private final Map<String, ShowSlot> showById = new LinkedHashMap<>();
    private final Map<String, List<ShowSlot>> showsByMovieCityDate = new LinkedHashMap<>();
    private final Map<String, Set<String>> occupiedByShow = new LinkedHashMap<>();
    private final Map<String, Booking> bookingsById = new LinkedHashMap<>();
    private final Map<String, Integer> seatPriceIndex = new LinkedHashMap<>();
    private final int totalSeatsPerHall;

    public CinemaStore() {
        for (SnackOption sn : SNACK_MENU) snackById.put(sn.id(), sn);
        for (PromoOffer of : OFFERS) offerByCode.put(of.code(), of);

        int total = 0;
        for (SeatTier tier : SEAT_TIERS) {
            for (String row : tier.rows()) {
                for (int n = 1; n <= tier.seatsPerRow(); n++) {
                    seatPriceIndex.put(row + n, tier.price());
                    total++;
                }
            }
        }
        this.totalSeatsPerHall = total;

        seedTheatres();
        seedMovies();
        seedEvents();
        seedShowtimes();
    }

    private void seedTheatres() {
        theatresByCity.put("Bengaluru", List.of(
                new Theatre("BLR-PVR1", "PVR: Orion Mall, Rajajinagar", "Dr Rajkumar Road", true, List.of("M-Ticket", "Food & Beverage", "IMAX")),
                new Theatre("BLR-INOX1", "INOX: Garuda Mall, Magrath Road", "Ashok Nagar", true, List.of("M-Ticket", "Food & Beverage", "Dolby Atmos")),
                new Theatre("BLR-CIN1", "Cinepolis: Nexus Shantiniketan", "Whitefield", false, List.of("M-Ticket", "Food & Beverage", "4K Laser")),
                new Theatre("BLR-PVR2", "PVR: Vega City, Bannerghatta", "JP Nagar", true, List.of("M-Ticket", "Food & Beverage", "4DX"))
        ));
        theatresByCity.put("Mumbai", List.of(
                new Theatre("MUM-PVR1", "PVR ICON: Phoenix Palladium", "Lower Parel", true, List.of("M-Ticket", "Food & Beverage", "IMAX")),
                new Theatre("MUM-INOX1", "INOX: R-City Mall, Ghatkopar", "Ghatkopar West", true, List.of("M-Ticket", "Food & Beverage", "Dolby Atmos")),
                new Theatre("MUM-CIN1", "Cinepolis: Andheri West", "Fun Republic", false, List.of("M-Ticket", "Food & Beverage", "VIP"))
        ));
        theatresByCity.put("Delhi-NCR", List.of(
                new Theatre("DEL-PVR1", "PVR Director's Cut: Ambience", "Vasant Kunj", true, List.of("M-Ticket", "Food & Beverage", "Luxe")),
                new Theatre("DEL-INOX1", "INOX: Nehru Place", "Epicuria Mall", true, List.of("M-Ticket", "Food & Beverage", "Dolby Atmos")),
                new Theatre("DEL-CIN1", "Cinepolis: DLF Avenue Saket", "Saket", true, List.of("M-Ticket", "Food & Beverage", "IMAX"))
        ));
        theatresByCity.put("Hyderabad", List.of(
                new Theatre("HYD-AMB1", "AMB Cinemas: Gachibowli", "Hitech City", true, List.of("M-Ticket", "Food & Beverage", "Dolby Atmos")),
                new Theatre("HYD-PVR1", "PVR: Nexus Mall, Kukatpally", "KPHB", true, List.of("M-Ticket", "Food & Beverage", "4K Laser")),
                new Theatre("HYD-INOX1", "INOX: GVK One, Banjara Hills", "Road No. 1", false, List.of("M-Ticket", "Food & Beverage"))
        ));
        theatresByCity.put("Chennai", List.of(
                new Theatre("CHN-SAT1", "SPI Sathyam Cinemas", "Royapettah", true, List.of("M-Ticket", "Food & Beverage", "Dolby Atmos")),
                new Theatre("CHN-PVR1", "PVR: Palazzo, Nexus Vijaya", "Vadapalani", true, List.of("M-Ticket", "Food & Beverage", "IMAX")),
                new Theatre("CHN-AGS1", "AGS Cinemas: OMR Navlur", "Navlur", false, List.of("M-Ticket", "Food & Beverage"))
        ));
        for (String city : List.of("Pune", "Kolkata", "Kochi", "Ahmedabad")) {
            theatresByCity.put(city, List.of(
                    new Theatre(city.substring(0, 3).toUpperCase(Locale.ROOT) + "-PVR1", "PVR ICON: Central Grand", city + " Downtown", true, List.of("M-Ticket", "Food & Beverage", "IMAX")),
                    new Theatre(city.substring(0, 3).toUpperCase(Locale.ROOT) + "-INOX1", "INOX: City Square Mall", "Main Boulevard", true, List.of("M-Ticket", "Food & Beverage", "Dolby Atmos")),
                    new Theatre(city.substring(0, 3).toUpperCase(Locale.ROOT) + "-CIN1", "Cinepolis: Westside Plaza", "West End", false, List.of("M-Ticket", "Food & Beverage"))
            ));
        }
    }

    private void seedMovies() {
        addMovie(new Movie(
                "starlight-odyssey",
                "Starlight Odyssey",
                "Beyond the last horizon lies a signal waiting to be answered.",
                List.of("Sci-Fi", "Adventure"),
                List.of("English", "Hindi", "Tamil"),
                List.of("IMAX 3D", "3D", "2D"),
                "UA 13+", 148, 9.1, "124.5K Votes", "25 Dec, 2026",
                "When a dormant deep-space beacon suddenly awakens beyond Neptune, a retired astrophysicist and a daring flight engineer embark on a rescue mission that bends time, gravity, and memory.",
                "#f59e0b", "#1e3a8a", true, false,
                List.of(
                        new Movie.CastMember("Maya Kapoor", "Dr. Elena Vance", "#3b82f6"),
                        new Movie.CastMember("Liam Brooks", "Cmdr. Aris Cole", "#f59e0b"),
                        new Movie.CastMember("Rhea Menon", "Flight Eng. Tara", "#10b981"),
                        new Movie.CastMember("Kenji Sato", "Director Hal", "#8b5cf6")
                ),
                List.of(
                        new Movie.CastMember("Nadia Verma", "Director", "#ec4899"),
                        new Movie.CastMember("Julian Grant", "Music", "#f97316")
                )
        ));

        addMovie(new Movie(
                "crimson-express",
                "Crimson Express",
                "One night. One train. Zero room for error.",
                List.of("Action", "Thriller"),
                List.of("Hindi", "Telugu", "Tamil"),
                List.of("2D", "IMAX 2D", "4DX"),
                "UA 16+", 136, 8.8, "96.2K Votes", "22 Dec, 2026",
                "A tactical courier boards the overnight sleeper train cutting through the Western Ghats carrying an encrypted ledger that could dismantle a decade-long cartel before sunrise.",
                "#ef4444", "#450a0a", true, false,
                List.of(
                        new Movie.CastMember("Arjun Nair", "Kabir Rao", "#ef4444"),
                        new Movie.CastMember("Zoya Sheikh", "Agent Meera", "#f59e0b"),
                        new Movie.CastMember("Vikram Dev", "Vikrant", "#64748b")
                ),
                List.of(
                        new Movie.CastMember("Rohan Malhotra", "Director", "#dc2626"),
                        new Movie.CastMember("Aarti Bose", "Action Choreography", "#f97316")
                )
        ));

        addMovie(new Movie(
                "monsoon-letters",
                "Monsoon Letters",
                "Some stories only find their ending when the rain returns.",
                List.of("Drama", "Romance"),
                List.of("Tamil", "Malayalam", "Hindi"),
                List.of("2D"),
                "U", 128, 9.0, "61.8K Votes", "18 Dec, 2026",
                "Inside a coastal post office slated for demolition, two strangers discover a bundle of undelivered letters spanning thirty monsoons and set out to return every single one.",
                "#14b8a6", "#134e4a", true, false,
                List.of(
                        new Movie.CastMember("Karthik S.", "Madhav", "#14b8a6"),
                        new Movie.CastMember("Nithya Rao", "Arundhati", "#f43f5e"),
                        new Movie.CastMember("Prakash M.", "Postmaster", "#a855f7")
                ),
                List.of(
                        new Movie.CastMember("Ananya Iyer", "Director", "#0d9488"),
                        new Movie.CastMember("Harish N.", "Music", "#0ea5e9")
                )
        ));

        addMovie(new Movie(
                "velvet-clockmaker",
                "The Velvet Clockmaker",
                "Every tick hides a secret in the city of gears.",
                List.of("Animation", "Fantasy"),
                List.of("English", "Hindi"),
                List.of("3D", "2D"),
                "U", 112, 8.7, "44.1K Votes", "20 Dec, 2026",
                "A curious apprentice discovers that her grandfather's brass pocket watch freezes time inside a rooftop clockwork village—just long enough to recover its stolen starlight.",
                "#a855f7", "#3b0764", true, false,
                List.of(
                        new Movie.CastMember("Tara Das", "Voice of Mira", "#a855f7"),
                        new Movie.CastMember("Owen Reed", "Voice of Gideon", "#f59e0b")
                ),
                List.of(
                        new Movie.CastMember("Marcus Lin", "Director", "#7c3aed"),
                        new Movie.CastMember("Clara Yu", "Art Director", "#ec4899")
                )
        ));

        addMovie(new Movie(
                "shadow-protocol",
                "Shadow Protocol",
                "Trust is the deadliest variable in the room.",
                List.of("Thriller", "Mystery"),
                List.of("English", "Hindi", "Telugu"),
                List.of("2D", "Dolby Atmos"),
                "UA 16+", 122, 8.5, "58.9K Votes", "19 Dec, 2026",
                "When a silent blackout erases six minutes from a global summit's security vault, an intelligence analyst must identify the insider before dawn without leaving the glass tower.",
                "#38bdf8", "#0f172a", true, true,
                List.of(
                        new Movie.CastMember("Elena Kost", "Rachel Cole", "#38bdf8"),
                        new Movie.CastMember("Dev Patel-Rao", "Arnav Sen", "#6366f1")
                ),
                List.of(
                        new Movie.CastMember("Soren Berg", "Director", "#0284c7")
                )
        ));

        addMovie(new Movie(
                "midnight-tiffin",
                "Midnight Tiffin Club",
                "Four friends, one food truck, endless chaos.",
                List.of("Comedy", "Drama"),
                List.of("Malayalam", "Tamil", "Kannada"),
                List.of("2D"),
                "U", 119, 8.6, "39.4K Votes", "24 Dec, 2026",
                "Four roommates accidentally enter a late-night culinary showdown and have seventy-two frantic hours to transform their leaky scooter cart into the city's hottest supper club.",
                "#f97316", "#7c2d12", true, false,
                List.of(
                        new Movie.CastMember("Rohan Menon", "Jithu", "#f97316"),
                        new Movie.CastMember("Akhil V.", "Sam", "#22c55e"),
                        new Movie.CastMember("Diya Joseph", "Anu", "#ec4899")
                ),
                List.of(
                        new Movie.CastMember("Basil Thomas", "Director", "#ea580c")
                )
        ));

        addMovie(new Movie(
                "echoes-of-hampi",
                "Echoes of Hampi",
                "Stone remembers what history tried to forget.",
                List.of("Historical", "Mystery"),
                List.of("Kannada", "Telugu", "Hindi"),
                List.of("2D", "IMAX 2D"),
                "UA 13+", 154, 9.2, "78.3K Votes", "26 Dec, 2026",
                "An architectural restorer uncovers a celestial resonance chamber beneath ancient ruins, triggering a race against relic hunters across the boulder-strewn plateau.",
                "#eab308", "#422006", false, true,
                List.of(
                        new Movie.CastMember("Rishabh K.", "Siddharth", "#eab308"),
                        new Movie.CastMember("Aditi Hegde", "Dr. Kavya", "#14b8a6")
                ),
                List.of(
                        new Movie.CastMember("Surya Rao", "Director", "#ca8a04")
                )
        ));

        addMovie(new Movie(
                "neon-drift-zero",
                "Neon Drift: Zero",
                "Speed is nothing without control.",
                List.of("Action", "Sci-Fi"),
                List.of("English", "Hindi"),
                List.of("IMAX 3D", "4DX", "2D"),
                "UA 13+", 131, 8.4, "52.0K Votes", "27 Dec, 2026",
                "In a rain-soaked coastal metropolis, an underground electric-bike racer enters a forbidden rooftop circuit to clear her brother's debt before midnight.",
                "#f43f5e", "#1e1b4b", false, true,
                List.of(
                        new Movie.CastMember("Sana Mir", "Kira", "#f43f5e"),
                        new Movie.CastMember("Ethan Park", "Vex", "#38bdf8")
                ),
                List.of(
                        new Movie.CastMember("Kai Tanaka", "Director", "#e11d48")
                )
        ));
    }

    private void addMovie(Movie m) {
        movies.add(m);
        movieById.put(m.getId(), m);
    }

    private void seedEvents() {
        List<EventItem> seeded = List.of(
                new EventItem("evt-standup", "Events", "Late Night Standup Jam", "Comedy • 90 mins", "The Courtyard Comedy Club", "Sat, 2 Jan", "08:00 PM", "English / Hindi", 499, "#f59e0b", "#1e1b4b", "FAST FILLING"),
                new EventItem("evt-indie-fest", "Events", "Sunset Indie Music Fest", "Live Concert • 4 hrs", "Phoenix Marketcity Arena", "Sun, 3 Jan", "05:30 PM", "Multi-lingual", 1299, "#ec4899", "#31102f", "TRENDING"),
                new EventItem("evt-vinyl", "Events", "Acoustic & Vinyl Night", "Music • 2 hrs", "Indiranagar Social Rooftop", "Fri, 1 Jan", "07:30 PM", "English", 699, "#14b8a6", "#0f2e2b", "NEW"),
                new EventItem("ply-glass", "Plays", "The Glass Veranda", "Theatre • 2 hrs", "Ranga Shankara Auditorium", "Sat, 2 Jan", "07:00 PM", "English", 350, "#a855f7", "#23123c", "CRITICS PICK"),
                new EventItem("ply-mumbai", "Plays", "Letters from Old Chowk", "Stage Drama • 1h 45m", "Chowdiah Memorial Hall", "Sun, 3 Jan", "06:30 PM", "Hindi", 450, "#f97316", "#3d1807", "SELLING FAST"),
                new EventItem("spt-t20", "Sports", "Premier City T20 Final", "Cricket • Stadium Live", "M. Chinnaswamy Stadium", "Sun, 10 Jan", "07:00 PM", "Live Event", 950, "#22c55e", "#0b2e19", "LIVE"),
                new EventItem("spt-run", "Sports", "Midnight Neon 10K Run", "Marathon • Fitness", "Cubbon Park Gate 1", "Sat, 9 Jan", "09:30 PM", "All Ages", 600, "#38bdf8", "#0b2136", "EARLY BIRD"),
                new EventItem("act-pottery", "Activities", "Weekend Wheel Pottery", "Workshop • 2 hrs", "Clay Studio, Koramangala", "Sat, 2 Jan", "11:00 AM", "English", 850, "#eab308", "#33280a", "HANDS-ON"),
                new EventItem("act-stargaze", "Activities", "Lakeside Stargazing Camp", "Outdoors • Overnight", "Nandi Foothills Basecamp", "Fri, 8 Jan", "06:00 PM", "Guided", 1499, "#6366f1", "#14183d", "LIMITED"),
                new EventItem("str-noir", "Stream", "Harbourline Noir (4K)", "Digital Premiere • Rent", "BookMySeat Stream", "Watch Anytime", "Instant HD", "English", 149, "#f84464", "#1c1f2e", "PREMIERE")
        );
        for (EventItem e : seeded) {
            events.add(e);
            eventById.put(e.id(), e);
        }
    }

    private void seedShowtimes() {
        String[] times = {"09:45 AM", "12:30 PM", "03:40 PM", "06:55 PM", "09:50 PM"};
        String[] screens = {"Audi 1", "Audi 2", "Audi 3", "Audi 4"};

        for (Movie movie : movies) {
            for (String city : CITIES) {
                List<Theatre> theatres = theatresByCity.get(city);
                for (DateOption date : DATES) {
                    String key = movie.getId() + "|" + city + "|" + date.key();
                    List<ShowSlot> slots = new ArrayList<>();
                    for (int t = 0; t < theatres.size(); t++) {
                        Theatre theatre = theatres.get(t);
                        int showCount = 3 + (Math.abs((movie.getId() + theatre.id() + date.key()).hashCode()) % 3);
                        for (int s = 0; s < showCount && s < times.length; s++) {
                            int timeIdx = (s + t) % times.length;
                            String time = times[timeIdx];
                            String format = movie.getFormats().get((t + s) % movie.getFormats().size());
                            String lang = movie.getLanguages().get(0);
                            String showId = movie.getId().substring(0, 3).toUpperCase(Locale.ROOT)
                                    + "-" + theatre.id()
                                    + "-" + date.day()
                                    + "-" + timeIdx;
                            ShowSlot slot = new ShowSlot(
                                    showId, movie.getId(), city, theatre.id(), theatre.name(),
                                    date.key(), date.label(), time, format, lang, screens[(t + s) % screens.length]
                            );
                            slots.add(slot);
                            showById.put(showId, slot);
                            Set<String> occupied = new TreeSet<>();
                            seedOccupancy(showId, occupied);
                            occupiedByShow.put(showId, occupied);
                        }
                    }
                    showsByMovieCityDate.put(key, slots);
                }
            }
        }
    }

    private void seedOccupancy(String showId, Set<String> occupied) {
        int hash = Math.abs(showId.hashCode());
        int mode = hash % 5;
        // Mix of AVAILABLE (~20%), FAST_FILLING (~55%), and ALMOST_FULL (~82%)
        int targetCount = switch (mode) {
            case 0, 1 -> 14 + (hash % 12); // available
            case 2, 3 -> 42 + (hash % 14); // fast filling
            default -> 70 + (hash % 10);   // almost full
        };
        List<String> allSeats = new ArrayList<>(seatPriceIndex.keySet());
        int step = 7 + (hash % 5);
        int idx = hash % allSeats.size();
        for (int i = 0; i < targetCount && occupied.size() < targetCount; i++) {
            occupied.add(allSeats.get(idx % allSeats.size()));
            idx += step;
        }
    }

    public synchronized List<Movie> getMovies() {
        return Collections.unmodifiableList(movies);
    }

    public synchronized List<EventItem> getEvents() {
        return Collections.unmodifiableList(events);
    }

    public synchronized Movie findMovie(String movieId) {
        return movieById.get(movieId);
    }

    public synchronized List<Theatre> getTheatres(String city) {
        return theatresByCity.getOrDefault(city, theatresByCity.get("Bengaluru"));
    }

    public synchronized List<ShowSlot> getShowSlots(String movieId, String city, String dateKey) {
        String resolvedCity = theatresByCity.containsKey(city) ? city : "Bengaluru";
        String resolvedDate = DATES.stream().anyMatch(d -> d.key().equals(dateKey)) ? dateKey : DATES.get(0).key();
        return showsByMovieCityDate.getOrDefault(movieId + "|" + resolvedCity + "|" + resolvedDate, List.of());
    }

    public synchronized ShowSlot findShow(String showId) {
        return showById.get(showId);
    }

    public synchronized String getAvailabilityStatus(String showId) {
        Set<String> occ = occupiedByShow.get(showId);
        if (occ == null) return "AVAILABLE";
        double ratio = (double) occ.size() / totalSeatsPerHall;
        if (ratio >= 0.78) return "ALMOST_FULL";
        if (ratio >= 0.45) return "FAST_FILLING";
        return "AVAILABLE";
    }

    public synchronized int getAvailableCount(String showId) {
        Set<String> occ = occupiedByShow.get(showId);
        return occ == null ? totalSeatsPerHall : Math.max(0, totalSeatsPerHall - occ.size());
    }

    public synchronized List<String> getOccupiedSeats(String showId) {
        Set<String> occ = occupiedByShow.get(showId);
        return occ == null ? null : new ArrayList<>(occ);
    }

    public synchronized Booking createMovieBooking(
            String showId,
            String languageOverride,
            List<String> requestedSeats,
            Map<String, Integer> snackQuantities,
            String promoCode,
            String paymentMethod,
            String customerName,
            String customerEmail,
            String customerPhone
    ) {
        ShowSlot show = showById.get(showId);
        if (show == null) throw new IllegalArgumentException("Selected showtime was not found.");
        Movie movie = movieById.get(show.movieId());
        if (customerName == null || customerName.isBlank()) throw new IllegalArgumentException("Please enter your name.");
        if (customerEmail == null || !customerEmail.contains("@")) throw new IllegalArgumentException("Please enter a valid email address.");
        if (requestedSeats == null || requestedSeats.isEmpty()) throw new IllegalArgumentException("Please select at least one seat.");

        Set<String> uniqueSeats = new TreeSet<>();
        for (String raw : requestedSeats) {
            String seat = raw.trim().toUpperCase(Locale.ROOT);
            if (!seatPriceIndex.containsKey(seat)) {
                throw new IllegalArgumentException("Invalid seat: " + seat);
            }
            uniqueSeats.add(seat);
        }
        if (uniqueSeats.size() > 8) throw new IllegalArgumentException("Maximum 8 seats allowed per booking.");

        Set<String> occupied = occupiedByShow.get(showId);
        for (String seat : uniqueSeats) {
            if (occupied.contains(seat)) {
                throw new IllegalStateException("Seat " + seat + " was just booked. Please pick another seat.");
            }
        }

        int ticketSubtotal = 0;
        for (String seat : uniqueSeats) ticketSubtotal += seatPriceIndex.get(seat);

        List<Booking.SnackLine> snackLines = new ArrayList<>();
        int snackTotal = 0;
        if (snackQuantities != null) {
            for (Map.Entry<String, Integer> entry : snackQuantities.entrySet()) {
                SnackOption opt = snackById.get(entry.getKey());
                int qty = entry.getValue() == null ? 0 : Math.min(10, Math.max(0, entry.getValue()));
                if (opt != null && qty > 0) {
                    int lineTotal = opt.price() * qty;
                    snackLines.add(new Booking.SnackLine(opt.id(), opt.name(), qty, opt.price(), lineTotal));
                    snackTotal += lineTotal;
                }
            }
        }

        int baseFee = uniqueSeats.size() * BASE_CONVENIENCE_FEE_PER_SEAT;
        int gst = (int) Math.round(baseFee * GST_RATE);
        int gross = ticketSubtotal + snackTotal + baseFee + gst;

        String appliedPromo = "";
        int discount = 0;
        if (promoCode != null && !promoCode.isBlank()) {
            String norm = promoCode.trim().toUpperCase(Locale.ROOT);
            PromoOffer offer = offerByCode.get(norm);
            if (offer != null && (ticketSubtotal + snackTotal) >= offer.minOrder()) {
                appliedPromo = offer.code();
                if ("FLAT".equals(offer.type())) {
                    discount = offer.value();
                } else {
                    discount = Math.min(250, (int) Math.round((ticketSubtotal + snackTotal) * (offer.value() / 100.0)));
                }
            }
        }

        int total = Math.max(0, gross - discount);
        occupied.addAll(uniqueSeats);

        String id = generateBookingId("BMS");
        Booking booking = new Booking(
                id, "MOVIE", showId, movie.getId(), movie.getTitle(),
                show.city(), show.theatreName() + " • " + show.screen(),
                show.dateLabel(), show.time(), show.format(),
                (languageOverride != null && !languageOverride.isBlank()) ? languageOverride : show.language(),
                customerName.trim(), customerEmail.trim(),
                customerPhone == null ? "" : customerPhone.trim(),
                (paymentMethod == null || paymentMethod.isBlank()) ? "UPI" : paymentMethod.trim(),
                new ArrayList<>(uniqueSeats), snackLines,
                ticketSubtotal, snackTotal, baseFee, gst,
                appliedPromo, discount, total,
                LocalDateTime.now().format(TS_FORMAT),
                movie.getAccentColor(), movie.getSecondaryColor()
        );
        bookingsById.put(id, booking);
        return booking;
    }

    public synchronized Booking createEventBooking(
            String eventId,
            int quantity,
            String promoCode,
            String paymentMethod,
            String customerName,
            String customerEmail,
            String customerPhone,
            String city
    ) {
        EventItem ev = eventById.get(eventId);
        if (ev == null) throw new IllegalArgumentException("Event not found.");
        if (quantity < 1 || quantity > 10) throw new IllegalArgumentException("Select between 1 and 10 passes.");
        if (customerName == null || customerName.isBlank()) throw new IllegalArgumentException("Please enter your name.");
        if (customerEmail == null || !customerEmail.contains("@")) throw new IllegalArgumentException("Please enter a valid email address.");

        int ticketSubtotal = ev.price() * quantity;
        int baseFee = quantity * 25;
        int gst = (int) Math.round(baseFee * GST_RATE);

        String appliedPromo = "";
        int discount = 0;
        if (promoCode != null && !promoCode.isBlank()) {
            String norm = promoCode.trim().toUpperCase(Locale.ROOT);
            PromoOffer offer = offerByCode.get(norm);
            if (offer != null && ticketSubtotal >= offer.minOrder()) {
                appliedPromo = offer.code();
                discount = "FLAT".equals(offer.type())
                        ? offer.value()
                        : Math.min(250, (int) Math.round(ticketSubtotal * (offer.value() / 100.0)));
            }
        }
        int total = Math.max(0, ticketSubtotal + baseFee + gst - discount);

        List<String> passes = new ArrayList<>();
        for (int i = 1; i <= quantity; i++) passes.add("PASS-" + i);

        String id = generateBookingId("EVT");
        Booking booking = new Booking(
                id, "EVENT", ev.id(), ev.id(), ev.title(),
                (city == null || city.isBlank()) ? "Bengaluru" : city,
                ev.venue(), ev.dateLabel(), ev.time(), ev.category(), ev.language(),
                customerName.trim(), customerEmail.trim(),
                customerPhone == null ? "" : customerPhone.trim(),
                (paymentMethod == null || paymentMethod.isBlank()) ? "UPI" : paymentMethod.trim(),
                passes, List.of(),
                ticketSubtotal, 0, baseFee, gst,
                appliedPromo, discount, total,
                LocalDateTime.now().format(TS_FORMAT),
                ev.accentColor(), ev.secondaryColor()
        );
        bookingsById.put(id, booking);
        return booking;
    }

    public synchronized List<Booking> getBookings() {
        List<Booking> list = new ArrayList<>(bookingsById.values());
        Collections.reverse(list);
        return list;
    }

    public synchronized boolean cancelBooking(String bookingId) {
        Booking removed = bookingsById.remove(bookingId);
        if (removed == null) return false;
        if ("MOVIE".equals(removed.getType())) {
            Set<String> occ = occupiedByShow.get(removed.getShowId());
            if (occ != null) occ.removeAll(removed.getSeats());
        }
        return true;
    }

    private String generateBookingId(String prefix) {
        for (int i = 0; i < 20; i++) {
            int code = ThreadLocalRandom.current().nextInt(10000, 99999);
            String candidate = prefix + "-" + code;
            if (!bookingsById.containsKey(candidate)) return candidate;
        }
        return prefix + "-" + (System.currentTimeMillis() % 1000000);
    }
}
