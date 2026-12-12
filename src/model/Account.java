package model;

import java.time.LocalDate;

/**
 * Plain data object representing a kiosk user or admin account.
 * {@code birthDate} is null for accounts created before birthdates were collected.
 */
public record Account(
        int id,
        String serialNo,
        String firstName,
        String lastName,
        String identifier,
        String role,
        LocalDate birthDate
) {
    public Account(
            int id,
            String serialNo,
            String firstName,
            String lastName,
            String identifier,
            String role
    ) {
        this(id, serialNo, firstName, lastName, identifier, role, null);
    }
}