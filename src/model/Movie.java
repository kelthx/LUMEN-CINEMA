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
        int seatsSold
) {}
