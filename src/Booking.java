import java.util.List;

public class Booking {
    public record SnackLine(String id, String name, int quantity, int unitPrice, int lineTotal) {}

    private final String bookingId;
    private final String type; // MOVIE or EVENT
    private final String showId;
    private final String itemId;
    private final String title;
    private final String city;
    private final String venue;
    private final String dateLabel;
    private final String time;
    private final String format;
    private final String language;
    private final String customerName;
    private final String customerEmail;
    private final String customerPhone;
    private final String paymentMethod;
    private final List<String> seats;
    private final List<SnackLine> snacks;
    private final int ticketSubtotal;
    private final int snackTotal;
    private final int convenienceFee;
    private final int gstAmount;
    private final String promoCode;
    private final int discountAmount;
    private final int totalAmount;
    private final String bookedAt;
    private final String accentColor;
    private final String secondaryColor;

    public Booking(
            String bookingId,
            String type,
            String showId,
            String itemId,
            String title,
            String city,
            String venue,
            String dateLabel,
            String time,
            String format,
            String language,
            String customerName,
            String customerEmail,
            String customerPhone,
            String paymentMethod,
            List<String> seats,
            List<SnackLine> snacks,
            int ticketSubtotal,
            int snackTotal,
            int convenienceFee,
            int gstAmount,
            String promoCode,
            int discountAmount,
            int totalAmount,
            String bookedAt,
            String accentColor,
            String secondaryColor
    ) {
        this.bookingId = bookingId;
        this.type = type;
        this.showId = showId;
        this.itemId = itemId;
        this.title = title;
        this.city = city;
        this.venue = venue;
        this.dateLabel = dateLabel;
        this.time = time;
        this.format = format;
        this.language = language;
        this.customerName = customerName;
        this.customerEmail = customerEmail;
        this.customerPhone = customerPhone;
        this.paymentMethod = paymentMethod;
        this.seats = List.copyOf(seats);
        this.snacks = List.copyOf(snacks);
        this.ticketSubtotal = ticketSubtotal;
        this.snackTotal = snackTotal;
        this.convenienceFee = convenienceFee;
        this.gstAmount = gstAmount;
        this.promoCode = promoCode;
        this.discountAmount = discountAmount;
        this.totalAmount = totalAmount;
        this.bookedAt = bookedAt;
        this.accentColor = accentColor;
        this.secondaryColor = secondaryColor;
    }

    public String getBookingId() { return bookingId; }
    public String getType() { return type; }
    public String getShowId() { return showId; }
    public String getItemId() { return itemId; }
    public String getTitle() { return title; }
    public String getCity() { return city; }
    public String getVenue() { return venue; }
    public String getDateLabel() { return dateLabel; }
    public String getTime() { return time; }
    public String getFormat() { return format; }
    public String getLanguage() { return language; }
    public String getCustomerName() { return customerName; }
    public String getCustomerEmail() { return customerEmail; }
    public String getCustomerPhone() { return customerPhone; }
    public String getPaymentMethod() { return paymentMethod; }
    public List<String> getSeats() { return seats; }
    public List<SnackLine> getSnacks() { return snacks; }
    public int getTicketSubtotal() { return ticketSubtotal; }
    public int getSnackTotal() { return snackTotal; }
    public int getConvenienceFee() { return convenienceFee; }
    public int getGstAmount() { return gstAmount; }
    public String getPromoCode() { return promoCode; }
    public int getDiscountAmount() { return discountAmount; }
    public int getTotalAmount() { return totalAmount; }
    public String getBookedAt() { return bookedAt; }
    public String getAccentColor() { return accentColor; }
    public String getSecondaryColor() { return secondaryColor; }
}
