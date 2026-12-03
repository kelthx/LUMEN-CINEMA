package model;

/**
 * Plain data object representing a kiosk user or admin account.
 */
public record Account(
        int id,
        String serialNo,
        String firstName,
        String lastName,
        String identifier,
        String role
) {}
