import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/**
 * Thread-safe Java engine demonstrating two-person concurrent seat booking
 * with a real server-side 3-minute (180s) hold lock and automatic expiry.
 */
public final class SeatHoldStore {
    public static final int HOLD_SECONDS = 180;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    public static final class SeatState {
        final String id;
        final String row;
        final String tier;
        final int price;
        String status = "AVAILABLE"; // AVAILABLE | HELD | SOLD
        String owner = null;         // null | "A" | "B" | "X"
        double remainingSec = 0;

        SeatState(String id, String row, String tier, int price) {
            this.id = id;
            this.row = row;
            this.tier = tier;
            this.price = price;
        }
    }

    public record Receipt(String bookingId, List<String> seats, int total) {}
    public record LogEntry(String time, String actor, String seatId, String type, String detail) {}
    public record ActionResult(int httpStatus, boolean ok, String action, String message, String stateJson) {}

    private static final Map<String, String> USER_NAMES = Map.of(
            "A", "Aarav",
            "B", "Priya"
    );

    private final Map<String, SeatState> seats = new LinkedHashMap<>();
    private final Map<String, List<Receipt>> receipts = new LinkedHashMap<>();
    private final List<LogEntry> logs = new ArrayList<>();
    private int blockedConflicts = 0;
    private int speed = 1;
    private long lastTickNanos = System.nanoTime();

    private final ScheduledExecutorService expiryScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "seat-hold-expiry");
        t.setDaemon(true);
        return t;
    });

    public SeatHoldStore() {
        reset();
        // Background Java scheduler checks and auto-expires 3-minute holds every 250ms
        expiryScheduler.scheduleAtFixedRate(this::tickExpiry, 250, 250, TimeUnit.MILLISECONDS);
    }

    public synchronized void reset() {
        seats.clear();
        String[][] tiers = {
                {"Prime", "350", "A", "B"},
                {"Classic", "250", "C", "D"}
        };
        for (String[] tier : tiers) {
            String label = tier[0];
            int price = Integer.parseInt(tier[1]);
            for (int r = 2; r < tier.length; r++) {
                String row = tier[r];
                for (int n = 1; n <= 8; n++) {
                    String id = row + n;
                    seats.put(id, new SeatState(id, row, label, price));
                }
            }
        }
        // Pre-seed two sold seats for realism
        SeatState a4 = seats.get("A4");
        SeatState a5 = seats.get("A5");
        a4.status = "SOLD";
        a4.owner = "X";
        a5.status = "SOLD";
        a5.owner = "X";

        receipts.clear();
        receipts.put("A", new ArrayList<>());
        receipts.put("B", new ArrayList<>());
        blockedConflicts = 0;
        logs.clear();
        lastTickNanos = System.nanoTime();
        addLog("Java Server", "Hall", "RELEASED", "Initialized hall (A4, A5 pre-sold). Thread-safe 03:00 hold scheduler active.");
    }

    private synchronized void tickExpiry() {
        long now = System.nanoTime();
        double dt = ((now - lastTickNanos) / 1_000_000_000.0) * speed;
        lastTickNanos = now;

        for (SeatState s : seats.values()) {
            if ("HELD".equals(s.status)) {
                s.remainingSec -= dt;
                if (s.remainingSec <= 0) {
                    String ownerName = userName(s.owner);
                    s.status = "AVAILABLE";
                    s.owner = null;
                    s.remainingSec = 0;
                    addLog(ownerName, s.id, "EXPIRED", "Server scheduler expired 03:00 hold — " + s.id + " auto-released to Available.");
                }
            }
        }
    }

    public synchronized ActionResult clickSeat(String userId, String seatId) {
        String u = normalizeUser(userId);
        String sid = seatId == null ? "" : seatId.trim().toUpperCase();
        SeatState seat = seats.get(sid);
        if (seat == null) {
            return new ActionResult(404, false, "ERROR", "Seat not found: " + sid, toStateJson());
        }

        String actor = userName(u);
        String other = userName("A".equals(u) ? "B" : "A");

        if ("SOLD".equals(seat.status)) {
            blockedConflicts++;
            String ownerName = "X".equals(seat.owner) ? "another customer" : userName(seat.owner);
            String msg = "Seat " + sid + " is already permanently sold to " + ownerName + ".";
            addLog(actor, sid, "BLOCKED", "Server rejected (409): seat already SOLD to " + ownerName + ".");
            return new ActionResult(409, false, "BLOCKED", msg, toStateJson());
        }

        if ("HELD".equals(seat.status) && !u.equals(seat.owner)) {
            blockedConflicts++;
            String left = formatTimer(seat.remainingSec);
            String msg = "Blocked! Seat " + sid + " is held by " + other + " (" + left + " left).";
            addLog(actor, sid, "BLOCKED", "Server rejected (409): locked by " + other + " with " + left + " remaining.");
            return new ActionResult(409, false, "BLOCKED", msg, toStateJson());
        }

        if ("HELD".equals(seat.status) && u.equals(seat.owner)) {
            seat.status = "AVAILABLE";
            seat.owner = null;
            seat.remainingSec = 0;
            String msg = "Released hold on seat " + sid + ". Now available for everyone.";
            addLog(actor, sid, "RELEASED", "Manually released hold on " + sid + " via Java server.");
            return new ActionResult(200, true, "RELEASED", msg, toStateJson());
        }

        // Lock seat atomically for 3 minutes (180s)
        seat.status = "HELD";
        seat.owner = u;
        seat.remainingSec = HOLD_SECONDS;
        String msg = "Held seat " + sid + " for 03:00! " + other + " cannot book it until timer ends.";
        addLog(actor, sid, "HELD", "Acquired synchronized lock on " + sid + " (₹" + seat.price + ") for 03:00.");
        return new ActionResult(200, true, "HELD", msg, toStateJson());
    }

    public synchronized ActionResult releaseAll(String userId) {
        String u = normalizeUser(userId);
        List<String> freed = new ArrayList<>();
        for (SeatState s : seats.values()) {
            if ("HELD".equals(s.status) && u.equals(s.owner)) {
                s.status = "AVAILABLE";
                s.owner = null;
                s.remainingSec = 0;
                freed.add(s.id);
            }
        }
        if (freed.isEmpty()) {
            return new ActionResult(200, true, "RELEASED", "No seats currently held.", toStateJson());
        }
        String joined = String.join(", ", freed);
        addLog(userName(u), joined, "RELEASED", "Released all held seats (" + freed.size() + ").");
        return new ActionResult(200, true, "RELEASED", "Released seat(s): " + joined + ".", toStateJson());
    }

    public synchronized ActionResult confirmBooking(String userId) {
        String u = normalizeUser(userId);
        List<String> booked = new ArrayList<>();
        int total = 0;
        for (SeatState s : seats.values()) {
            if ("HELD".equals(s.status) && u.equals(s.owner)) {
                s.status = "SOLD";
                s.remainingSec = 0;
                booked.add(s.id);
                total += s.price;
            }
        }
        if (booked.isEmpty()) {
            return new ActionResult(400, false, "ERROR", "Hold at least one seat before confirming.", toStateJson());
        }
        Collections.sort(booked);
        String bookingId = "BMS-" + u + ThreadLocalRandom.current().nextInt(100, 999);
        receipts.get(u).add(0, new Receipt(bookingId, booked, total));
        String joined = String.join(", ", booked);
        String msg = "Confirmed! " + bookingId + " booked " + joined + " (₹" + total + ").";
        addLog(userName(u), joined, "BOOKED", "Confirmed " + bookingId + " (₹" + total + "). Seats permanently SOLD.");
        return new ActionResult(200, true, "BOOKED", msg, toStateJson());
    }

    public synchronized ActionResult expireAllNow() {
        List<String> expired = new ArrayList<>();
        for (SeatState s : seats.values()) {
            if ("HELD".equals(s.status)) {
                String ownerName = userName(s.owner);
                s.status = "AVAILABLE";
                s.owner = null;
                s.remainingSec = 0;
                expired.add(s.id);
                addLog(ownerName, s.id, "EXPIRED", "Hold expired immediately (demo trigger) — " + s.id + " released.");
            }
        }
        String msg = expired.isEmpty()
                ? "No active holds to expire."
                : "Expired and released " + expired.size() + " hold(s): " + String.join(", ", expired) + ".";
        return new ActionResult(200, true, "EXPIRED", msg, toStateJson());
    }

    public synchronized void setSpeed(int newSpeed) {
        if (newSpeed == 1 || newSpeed == 10 || newSpeed == 60) {
            this.speed = newSpeed;
            addLog("Java Server", "Timer", "RELEASED", "Countdown speed changed to " + newSpeed + "×.");
        }
    }

    public synchronized void clearLogs() {
        logs.clear();
    }

    /**
     * Spawns two real Java threads that race simultaneously via CountDownLatch
     * to lock the target seat (default C4), demonstrating genuine synchronized mutual exclusion.
     */
    public ActionResult simulateRace(String seatId) {
        String sid = (seatId == null || seatId.isBlank()) ? "C4" : seatId.trim().toUpperCase();
        synchronized (this) {
            SeatState s = seats.get(sid);
            if (s != null && !"AVAILABLE".equals(s.status)) {
                s.status = "AVAILABLE";
                s.owner = null;
                s.remainingSec = 0;
            }
        }

        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(2);
        ActionResult[] results = new ActionResult[2];

        Thread tA = new Thread(() -> {
            try { startGate.await(); } catch (InterruptedException ignored) {}
            results[0] = clickSeat("A", sid);
            doneLatch.countDown();
        }, "thread-Aarav");

        Thread tB = new Thread(() -> {
            try { startGate.await(); } catch (InterruptedException ignored) {}
            results[1] = clickSeat("B", sid);
            doneLatch.countDown();
        }, "thread-Priya");

        tA.start();
        tB.start();
        startGate.countDown(); // Release both Java threads at the exact same instant!
        try {
            doneLatch.await(3, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {}

        String winner = (results[0] != null && results[0].ok()) ? "Aarav" : "Priya";
        String loser = "Aarav".equals(winner) ? "Priya" : "Aarav";
        synchronized (this) {
            addLog("Java Threads", sid, "HELD", "2 threads raced via CountDownLatch — " + winner + " won the lock, " + loser + " got 409 Conflict.");
            return new ActionResult(
                    200,
                    true,
                    "RACE",
                    "Real 2-thread race complete: " + winner + " won seat " + sid + "; " + loser + " was blocked (409).",
                    toStateJson()
            );
        }
    }

    public synchronized String toStateJson() {
        int avail = 0, held = 0, sold = 0;
        StringBuilder seatsJson = new StringBuilder("[");
        int i = 0;
        for (SeatState s : seats.values()) {
            if ("AVAILABLE".equals(s.status)) avail++;
            else if ("HELD".equals(s.status)) held++;
            else sold++;

            if (i++ > 0) seatsJson.append(',');
            seatsJson.append('{')
                     .append("\"id\":").append(JsonUtil.str(s.id)).append(',')
                     .append("\"row\":").append(JsonUtil.str(s.row)).append(',')
                     .append("\"tier\":").append(JsonUtil.str(s.tier)).append(',')
                     .append("\"price\":").append(s.price).append(',')
                     .append("\"status\":").append(JsonUtil.str(s.status)).append(',')
                     .append("\"owner\":").append(JsonUtil.str(s.owner)).append(',')
                     .append("\"remainingSec\":").append(Math.max(0, Math.ceil(s.remainingSec)))
                     .append('}');
        }
        seatsJson.append(']');

        StringBuilder logsJson = new StringBuilder("[");
        for (int j = 0; j < logs.size(); j++) {
            LogEntry l = logs.get(j);
            if (j > 0) logsJson.append(',');
            logsJson.append('{')
                    .append("\"time\":").append(JsonUtil.str(l.time())).append(',')
                    .append("\"actor\":").append(JsonUtil.str(l.actor())).append(',')
                    .append("\"seatId\":").append(JsonUtil.str(l.seatId())).append(',')
                    .append("\"type\":").append(JsonUtil.str(l.type())).append(',')
                    .append("\"detail\":").append(JsonUtil.str(l.detail()))
                    .append('}');
        }
        logsJson.append(']');

        return "{"
                + "\"holdDurationSec\":" + HOLD_SECONDS + ","
                + "\"speed\":" + speed + ","
                + "\"blockedConflicts\":" + blockedConflicts + ","
                + "\"availableCount\":" + avail + ","
                + "\"heldCount\":" + held + ","
                + "\"soldCount\":" + sold + ","
                + "\"seats\":" + seatsJson + ","
                + "\"receipts\":{"
                + "\"A\":" + receiptsToJson(receipts.get("A")) + ","
                + "\"B\":" + receiptsToJson(receipts.get("B"))
                + "},"
                + "\"logs\":" + logsJson
                + "}";
    }

    private String receiptsToJson(List<Receipt> list) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            Receipt r = list.get(i);
            if (i > 0) sb.append(',');
            sb.append('{')
              .append("\"bookingId\":").append(JsonUtil.str(r.bookingId())).append(',')
              .append("\"seats\":").append(JsonUtil.stringArray(r.seats())).append(',')
              .append("\"total\":").append(r.total())
              .append('}');
        }
        return sb.append(']').toString();
    }

    private void addLog(String actor, String seatId, String type, String detail) {
        logs.add(0, new LogEntry(LocalTime.now().format(TIME_FMT), actor, seatId, type, detail));
        if (logs.size() > 80) logs.remove(logs.size() - 1);
    }

    private static String normalizeUser(String userId) {
        return "B".equalsIgnoreCase(userId) ? "B" : "A";
    }

    private static String userName(String userId) {
        return USER_NAMES.getOrDefault(userId, "Customer");
    }

    private static String formatTimer(double sec) {
        int s = Math.max(0, (int) Math.ceil(sec));
        return String.format("%02d:%02d", s / 60, s % 60);
    }
}
