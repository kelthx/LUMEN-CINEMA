package model;

/**
 * A movie registered in the system (poster, title, description, rating). It is
 * not visible to kiosk users until a schedule is added for it.
 */
public record CatalogMovie(
        int id,
        String title,
        String description,
        String posterPath,
        int scheduleCount,
        Rating rating
) {
    @Override
    public String toString() {
        return title;
    }
}