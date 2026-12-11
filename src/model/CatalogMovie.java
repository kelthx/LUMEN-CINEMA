package model;

/**
 * A movie registered in the system (poster, title, description). It is not
 * visible to kiosk users until a schedule is added for it.
 */
public record CatalogMovie(
        int id,
        String title,
        String description,
        String posterPath,
        int scheduleCount
) {
    @Override
    public String toString() {
        return title;
    }
}