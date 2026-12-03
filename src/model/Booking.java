package model;

/**
 * Plain data object representing a customer ticket booking / completed sale.
 */
public record Booking(
        int id,
        String code,
        int accountId,
        String accountSerial,
        String customerName,
        int movieId,
        String movieTitle,
        String showDate,
        String showTime,
        String hall,
        String format,
        String seats,
        String ticketTypes,
        int seatCount,
        String snacks,
        double discount,
        double total,
        String paymentMethod,
        double paymentFee,
        String status,
        String soldAt
) {}
