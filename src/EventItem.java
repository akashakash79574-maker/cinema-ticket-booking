public record EventItem(
        String id,
        String category, // Events, Plays, Sports, Activities, Stream
        String title,
        String subtitle,
        String venue,
        String dateLabel,
        String time,
        String language,
        int price,
        String accentColor,
        String secondaryColor,
        String badge
) {}
