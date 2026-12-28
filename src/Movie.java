import java.util.List;

public class Movie {
    public record CastMember(String name, String role, String color) {}

    private final String id;
    private final String title;
    private final String tagline;
    private final List<String> genres;
    private final List<String> languages;
    private final List<String> formats;
    private final String certificate;
    private final int durationMinutes;
    private final double rating;
    private final String votes;
    private final String releaseDate;
    private final String synopsis;
    private final String accentColor;
    private final String secondaryColor;
    private final boolean recommended;
    private final boolean premiere;
    private final List<CastMember> cast;
    private final List<CastMember> crew;

    public Movie(
            String id,
            String title,
            String tagline,
            List<String> genres,
            List<String> languages,
            List<String> formats,
            String certificate,
            int durationMinutes,
            double rating,
            String votes,
            String releaseDate,
            String synopsis,
            String accentColor,
            String secondaryColor,
            boolean recommended,
            boolean premiere,
            List<CastMember> cast,
            List<CastMember> crew
    ) {
        this.id = id;
        this.title = title;
        this.tagline = tagline;
        this.genres = List.copyOf(genres);
        this.languages = List.copyOf(languages);
        this.formats = List.copyOf(formats);
        this.certificate = certificate;
        this.durationMinutes = durationMinutes;
        this.rating = rating;
        this.votes = votes;
        this.releaseDate = releaseDate;
        this.synopsis = synopsis;
        this.accentColor = accentColor;
        this.secondaryColor = secondaryColor;
        this.recommended = recommended;
        this.premiere = premiere;
        this.cast = List.copyOf(cast);
        this.crew = List.copyOf(crew);
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getTagline() { return tagline; }
    public List<String> getGenres() { return genres; }
    public List<String> getLanguages() { return languages; }
    public List<String> getFormats() { return formats; }
    public String getCertificate() { return certificate; }
    public int getDurationMinutes() { return durationMinutes; }
    public double getRating() { return rating; }
    public String getVotes() { return votes; }
    public String getReleaseDate() { return releaseDate; }
    public String getSynopsis() { return synopsis; }
    public String getAccentColor() { return accentColor; }
    public String getSecondaryColor() { return secondaryColor; }
    public boolean isRecommended() { return recommended; }
    public boolean isPremiere() { return premiere; }
    public List<CastMember> getCast() { return cast; }
    public List<CastMember> getCrew() { return crew; }
}
