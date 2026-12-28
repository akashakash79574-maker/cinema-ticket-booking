# BookMySeat — BookMyShow-Style Ticket Booking System (Java)

A full-featured, zero-dependency **Java** entertainment & cinema ticket booking web application modeled after the **BookMyShow** workflow, layout, and visual system. Uses Java's built-in `com.sun.net.httpserver.HttpServer` to serve a multi-view SPA and an in-memory REST API.

## Complete User Flow

1. **Home & Discovery**
   - Two-tier white/light header (`bookmyseat` logo, live global search dropdown across movies & events, City Picker for 9 Indian cities, Bookings badge, Sign In profile).
   - Secondary category tabs (`Movies`, `Stream`, `Events`, `Plays`, `Sports`, `Activities`) + `Offers` modal.
   - Auto-advancing promotional hero carousel.
   - **Recommended Movies** 2:3 portrait grid with black rating/votes strip & Language/Format/Genre filters.
   - Signature dark slate-navy **PREMIERE** band (`#2B3148`) + **The Best Of Live Events**.
2. **Movie Details Page**
   - Backdrop banner, rating box (`★ 9.1/10`), format & language tags, cast & crew circular avatars, and **`Book tickets`** CTA.
   - Language & Format selector modal (`English / Hindi / Tamil` × `IMAX 3D / 3D / 2D`).
3. **Theatre & Showtimes Matrix**
   - Date strip (`MON 28 DEC` – `THU 31 DEC`), time-of-day filter, and favourite theatre toggle.
   - City-specific multiplexes (*PVR*, *INOX*, *Cinepolis*, *AMB*, *Sathyam*) with M-Ticket / F&B / Cancellation badges.
   - Live occupancy color-coded showtime pills: **Available** (green), **Fast Filling** (amber), **Almost Full** (red).
4. **How Many Seats? + Interactive Seat Layout**
   - Signature seat count picker (`1`–`8`) with dynamic vehicle progression SVG + tier price strip.
   - Full seat map grouped top-to-bottom: **RECLINER ₹490** (A–B), **PRIME ₹280** (C–F), **CLASSIC ₹180** (G–I), bottom screen trapezoid (*All eyes this way please!*), quick showtime switcher, and contiguous auto-selection.
5. **F&B Add-ons, Promo Codes & Checkout**
   - *"Grab a bite!"* menu with category tabs and `+`/`−` quantity steppers.
   - Expandable convenience fee (`₹30/seat` + `18% GST`), promo code input (`BMS150`, `FIRST100`, `WEEKEND20`), and contact details autofill.
   - Payment method modal (UPI / Card / Net Banking / Wallet).
6. **Confirmed M-Ticket & My Bookings**
   - Vertical perforated M-Ticket pass with SVG QR code, booking ID, breakdown, and print stylesheet (`Ctrl+P`).
   - **My Bookings** drawer with view ticket & one-click cancellation (releases seats immediately on the Java server).

## API Endpoints

| Method | Endpoint | Description |
|--------|----------|-------------|
| `GET` | `/api/catalog` | Returns cities, dates, movies, events, snacks, offers & fees |
| `GET` | `/api/movies/{id}/showtimes?city=...&date=...` | Theatres & showtimes with live availability status |
| `GET` | `/api/shows/{showId}/seats` | Seat tiers and live occupied seat list |
| `POST` | `/api/bookings` | Books movie seats + F&B + promo + GST calculation |
| `POST` | `/api/event-bookings` | Books live events, plays, sports, activities, or stream passes |
| `GET` | `/api/bookings` | Lists all confirmed bookings |
| `DELETE` | `/api/bookings/{bookingId}` | Cancels booking & releases movie seats |

## How to Run

Double-click `run.bat` or run:

```powershell
.\run.ps1
```

Then open **http://localhost:8080**.

## Live Demo & Concurrency Comparator

- **Two-Person 3-Minute Seat Hold Comparator (Default)**: https://cinema-ticket-booking-self.vercel.app *(local: `http://localhost:8080/`)*
  - Powered by `src/SeatHoldStore.java` using Java `synchronized` locking, a `ScheduledExecutorService` 3-minute auto-expiry timer, real HTTP `409 Conflict` rejections, and a 2-thread `CountDownLatch` race simulation.
- **BookMySeat App (Vercel)**: https://cinema-ticket-booking-self.vercel.app/bookmyseat *(local: `http://localhost:8080/bookmyseat`)*

## Deploy to Vercel

Includes `Dockerfile.vercel` (multi-stage `eclipse-temurin:21-jdk-alpine` → `21-jre-alpine` serving on `$PORT` / port `80`). Run:

```powershell
vercel deploy --prod
```
