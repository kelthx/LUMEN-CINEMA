package model;

import java.time.LocalDate;
import java.time.Period;
import java.util.Locale;

/**
 * Movie rating that decides who may order tickets.
 * G and PG are open to all ages. R-13, R-16 and R-18 only allow viewers
 * of that age and above.
 */
public enum Rating {
    G("G", 0, "All ages can order"),
    PG("PG", 0, "All ages can order"),
    R13("R-13", 13, "Only viewers aged 13 and above"),
    R16("R-16", 16, "Only viewers aged 16 and above"),
    R18("R-18", 18, "Only viewers aged 18 and above");

    private final String code;
    private final int minAge;
    private final String description;

    Rating(String code, int minAge, String description) {
        this.code = code;
        this.minAge = minAge;
        this.description = description;
    }

    /** The short code stored in the database and shown to customers, e.g. {@code R-16}. */
    public String code() {
        return code;
    }

    /** Minimum viewer age, or 0 when every age may order. */
    public int minAge() {
        return minAge;
    }

    public String description() {
        return description;
    }

    public boolean isRestricted() {
        return minAge > 0;
    }

    /**
     * Whether a viewer born on {@code birthDate} may order on {@code on}.
     * A missing birthdate is only allowed for unrestricted ratings.
     */
    public boolean allows(LocalDate birthDate, LocalDate on) {
        if (minAge <= 0) {
            return true;
        }
        if (birthDate == null || on == null) {
            return false;
        }
        return Period.between(birthDate, on).getYears() >= minAge;
    }

    /** Reads a stored code, falling back to {@link #G} when blank or unknown. */
    public static Rating parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return G;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT)
                .replace("-", "").replace("_", "").replace(" ", "");
        for (Rating r : values()) {
            if (r.code.replace("-", "").equals(normalized) || r.name().equals(normalized)) {
                return r;
            }
        }
        return G;
    }

    @Override
    public String toString() {
        return code + " \u2014 " + description;
    }
}