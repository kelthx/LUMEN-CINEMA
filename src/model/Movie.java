package model;

/**
 * Plain data object representing a movie and its screening details.
 */
public record Movie(
        int id,
        String title,
        String description,
        String posterPath,
        String format,
        String hall,
        String showDate,
        String showTime,
        double price,
        boolean comingSoon,
        int seatsSold,
        String blockedSeats,
        String openDate,
        String openTime,
        Rating rating
) {
    public Movie(
            int id,
            String title,
            String description,
            String posterPath,
            String format,
            String hall,
            String showDate,
            String showTime,
            double price,
            boolean comingSoon,
            int seatsSold,
            String blockedSeats,
            String openDate,
            String openTime
    ) {
        this(id, title, description, posterPath, format, hall, showDate, showTime,
                price, comingSoon, seatsSold, blockedSeats, openDate, openTime, Rating.G);
    }

    public Movie(
            int id,
            String title,
            String description,
            String posterPath,
            String format,
            String hall,
            String showDate,
            String showTime,
            double price,
            boolean comingSoon,
            int seatsSold
    ) {
        this(id, title, description, posterPath, format, hall, showDate, showTime,
                price, comingSoon, seatsSold, "", "", "", Rating.G);
    }
}