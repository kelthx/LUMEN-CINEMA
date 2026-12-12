package db;

import model.Account;
import model.Booking;
import model.Movie;
import model.Rating;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * SQLite database setup and data access layer for Lumen Cinema.
 */
public final class Database {

    public static final String ROLE_USER = "USER";
    public static final String ROLE_ADMIN = "ADMIN";

    public static final String BOOKING_QUEUED = "QUEUED";
    public static final String BOOKING_PAID = "PAID";
    public static final String BOOKING_CANCELLED = "CANCELLED";

    // Default seeded credentials
    public static final String DEFAULT_ADMIN_USERNAME = "admin";
    public static final String DEFAULT_ADMIN_PASSWORD = "admin123";
    public static final String DEFAULT_USER_EMAIL = "user@lumencinema.com";
    public static final String DEFAULT_USER_PASSWORD = "password123";
    private static final LocalDate DEFAULT_USER_BIRTHDATE = LocalDate.of(1990, 1, 1);

    private static final String DB_FILE = "cinema.db";
    private static final String DB_URL = "jdbc:sqlite:" + DB_FILE;

    private static final int PBKDF2_ITERATIONS = 65_536;
    private static final int PBKDF2_KEY_BITS = 256;
    private static final SecureRandom RNG = new SecureRandom();

    private static volatile boolean initialized = false;

    private Database() {
    }

    /** Aggregated ticket, revenue, and discount totals for one reporting window. */
    public record PeriodStats(int tickets, double revenue, double discounts) {
    }

    /** Sales dashboard metrics for Today, This Week, This Month, and This Year. */
    public record SalesSummary(PeriodStats today, PeriodStats week, PeriodStats month, PeriodStats year) {
    }

    /**
     * Ensures {@code cinema.db} exists, creates all schema tables if absent,
     * and seeds the default user and admin credentials when missing.
     */
    public static synchronized void init() {
        if (initialized)
            return;

        try (Connection conn = rawConnect(); Statement st = conn.createStatement()) {
            st.execute("""
                    CREATE TABLE IF NOT EXISTS accounts (
                        id            INTEGER PRIMARY KEY AUTOINCREMENT,
                        serial_no        TEXT NOT NULL UNIQUE,
                        first_name    TEXT NOT NULL,
                        last_name     TEXT NOT NULL,
                        identifier    TEXT NOT NULL UNIQUE COLLATE NOCASE,
                        password_hash TEXT NOT NULL,
                        role          TEXT NOT NULL CHECK (role IN ('USER', 'ADMIN')),
                        birthdate     TEXT NOT NULL DEFAULT '',
                        created_at    TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
                    )
                    """);
            ensureAccountColumns(conn);

            st.execute("""
                    CREATE TABLE IF NOT EXISTS movies (
                        id             INTEGER PRIMARY KEY AUTOINCREMENT,
                        title          TEXT NOT NULL,
                        description    TEXT NOT NULL DEFAULT '',
                        poster_path    TEXT NOT NULL DEFAULT '',
                        format         TEXT NOT NULL,
                        hall           TEXT NOT NULL,
                        show_date      TEXT NOT NULL DEFAULT '',
                        show_time      TEXT NOT NULL DEFAULT '',
                        price          REAL NOT NULL DEFAULT 0,
                        is_coming_soon INTEGER NOT NULL DEFAULT 0,
                        seats_sold     INTEGER NOT NULL DEFAULT 0,
                        blocked_seats  TEXT NOT NULL DEFAULT '',
                        open_date      TEXT NOT NULL DEFAULT '',
                        open_time      TEXT NOT NULL DEFAULT '',
                        rating         TEXT NOT NULL DEFAULT 'G',
                        created_at     TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
                    )
                    """);
            ensureMovieColumns(conn);

            st.execute("""
                    CREATE TABLE IF NOT EXISTS bookings (
                        id             INTEGER PRIMARY KEY AUTOINCREMENT,
                        code           TEXT NOT NULL UNIQUE,
                        account_id     INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
                        movie_id       INTEGER NOT NULL REFERENCES movies(id) ON DELETE CASCADE,
                        seats          TEXT NOT NULL,
                        ticket_types   TEXT NOT NULL DEFAULT '',
                        seat_count     INTEGER NOT NULL DEFAULT 1,
                        snacks         TEXT NOT NULL DEFAULT '',
                        discount       REAL NOT NULL DEFAULT 0,
                        total          REAL NOT NULL DEFAULT 0,
                        payment_method TEXT NOT NULL DEFAULT '',
                        payment_fee   REAL NOT NULL DEFAULT 0,
                        status         TEXT NOT NULL CHECK (status IN ('QUEUED', 'PAID', 'CANCELLED')) DEFAULT 'QUEUED',
                        sold_at        TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
                    )
                    """);

            seedDefaultAccounts(conn);
            initialized = true;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to initialize SQLite database: " + DB_FILE, e);
        }
    }

    private static Set<String> columnsOf(Connection conn, String table) throws SQLException {
        Set<String> cols = new HashSet<>();
        try (Statement st = conn.createStatement();
                ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                cols.add(rs.getString("name").toLowerCase(Locale.ROOT));
            }
        }
        return cols;
    }

    private static void ensureAccountColumns(Connection conn) throws SQLException {
        Set<String> cols = columnsOf(conn, "accounts");
        if (!cols.contains("birthdate")) {
            try (Statement st = conn.createStatement()) {
                st.execute("ALTER TABLE accounts ADD COLUMN birthdate TEXT NOT NULL DEFAULT ''");
            }
        }
    }

    private static void ensureMovieColumns(Connection conn) throws SQLException {
        Set<String> cols = columnsOf(conn, "movies");
        try (Statement st = conn.createStatement()) {
            if (!cols.contains("blocked_seats")) {
                st.execute("ALTER TABLE movies ADD COLUMN blocked_seats TEXT NOT NULL DEFAULT ''");
            }
            if (!cols.contains("open_date")) {
                st.execute("ALTER TABLE movies ADD COLUMN open_date TEXT NOT NULL DEFAULT ''");
            }
            if (!cols.contains("open_time")) {
                st.execute("ALTER TABLE movies ADD COLUMN open_time TEXT NOT NULL DEFAULT ''");
            }
            if (!cols.contains("rating")) {
                st.execute("ALTER TABLE movies ADD COLUMN rating TEXT NOT NULL DEFAULT 'G'");
            }
        }
    }

    private static Connection rawConnect() throws SQLException {
        Connection conn = DriverManager.getConnection(DB_URL);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON");
            st.execute("PRAGMA busy_timeout = 5000");
        }
        return conn;
    }

    private static Connection connect() throws SQLException {
        if (!initialized)
            init();
        return rawConnect();
    }

    private static void seedDefaultAccounts(Connection conn) throws SQLException {
        if (countAccountsByRole(conn, ROLE_ADMIN) == 0) {
            insertAccount(conn, "ADM-00001", "System", "Admin",
                    DEFAULT_ADMIN_USERNAME, DEFAULT_ADMIN_PASSWORD.toCharArray(), ROLE_ADMIN, null);
        }
        if (countAccountsByRole(conn, ROLE_USER) == 0) {
            insertAccount(conn, "USR-00001", "Juan", "Dela Cruz",
                    DEFAULT_USER_EMAIL, DEFAULT_USER_PASSWORD.toCharArray(), ROLE_USER, DEFAULT_USER_BIRTHDATE);
        }
        // The seeded demo user may predate birthdates; give it one so it can still order
        try (PreparedStatement ps = conn.prepareStatement("""
                UPDATE accounts SET birthdate = ?
                WHERE identifier = ? COLLATE NOCASE AND role = ? AND birthdate = ''
                """)) {
            ps.setString(1, DEFAULT_USER_BIRTHDATE.toString());
            ps.setString(2, DEFAULT_USER_EMAIL);
            ps.setString(3, ROLE_USER);
            ps.executeUpdate();
        }
    }

    private static int countAccountsByRole(Connection conn, String role) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM accounts WHERE role = ?")) {
            ps.setString(1, role);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private static Account insertAccount(
            Connection conn,
            String serialNo,
            String firstName,
            String lastName,
            String identifier,
            char[] password,
            String role,
            LocalDate birthDate) throws SQLException {
        String sql = """
                INSERT INTO accounts (serial_no, first_name, last_name, identifier, password_hash, role, birthdate)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        String hash = hashPassword(password);
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, serialNo);
            ps.setString(2, firstName.trim());
            ps.setString(3, lastName.trim());
            ps.setString(4, identifier.trim());
            ps.setString(5, hash);
            ps.setString(6, role);
            ps.setString(7, birthDate == null ? "" : birthDate.toString());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                int id = keys.next() ? keys.getInt(1) : 0;
                return new Account(id, serialNo, firstName.trim(), lastName.trim(), identifier.trim(), role,
                        birthDate);
            }
        }
    }

    // =========================================================================
    // Accounts & Authentication
    // =========================================================================

    /**
     * Authenticates an account for the given role ({@link #ROLE_USER} or
     * {@link #ROLE_ADMIN}).
     *
     * @return the matching {@link Account}, or {@code null} if credentials are
     *         invalid
     */
    public static Account authenticate(String identifier, char[] password, String role) {
        if (identifier == null || identifier.isBlank() || password == null || password.length == 0) {
            return null;
        }
        String sql = """
                SELECT id, serial_no, first_name, last_name, identifier, password_hash, role, birthdate
                FROM accounts
                WHERE identifier = ? COLLATE NOCASE AND role = ?
                """;
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, identifier.trim());
            ps.setString(2, role);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next())
                    return null;
                String storedHash = rs.getString("password_hash");
                if (!verifyPassword(password, storedHash))
                    return null;
                return mapAccount(rs);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to authenticate account", e);
        }
    }

    /**
     * Registers a new kiosk user account with a generated {@code USR-XXXXX} serial
     * number.
     *
     * @throws IllegalArgumentException if the email is already registered or the
     *                                  birthdate is missing or in the future
     */
    public static Account createUserAccount(String firstName, String lastName, String email, char[] password,
            LocalDate birthDate) {
        if (birthDate == null) {
            throw new IllegalArgumentException("Birthdate is required.");
        }
        if (birthDate.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Birthdate cannot be in the future.");
        }
        String cleanEmail = email.trim();
        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement check = conn.prepareStatement(
                        "SELECT 1 FROM accounts WHERE identifier = ? COLLATE NOCASE")) {
                    check.setString(1, cleanEmail);
                    try (ResultSet rs = check.executeQuery()) {
                        if (rs.next()) {
                            throw new IllegalArgumentException("An account with this email already exists.");
                        }
                    }
                }

                String serial = generateSerialNo(conn, ROLE_USER);
                Account created = insertAccount(conn, serial, firstName, lastName, cleanEmail, password, ROLE_USER,
                        birthDate);
                conn.commit();
                return created;
            } catch (RuntimeException | SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to create user account", e);
        }
    }

    /**
     * Returns the first account matching {@code role} (used when running standalone
     * screen previews).
     */
    public static Account getDefaultAccountByRole(String role) {
        String sql = """
                SELECT id, serial_no, first_name, last_name, identifier, role, birthdate
                FROM accounts
                WHERE role = ?
                ORDER BY id ASC
                LIMIT 1
                """;
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, role);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapAccount(rs) : null;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load default account", e);
        }
    }

    /**
     * Lists accounts matching an optional search term across serial number, name,
     * and email/username.
     */
    public static List<Account> getAccounts(String search) {
        String query = search == null ? "" : search.trim();
        boolean hasFilter = !query.isEmpty();
        String sql = hasFilter
                ? """
                        SELECT id, serial_no, first_name, last_name, identifier, role, birthdate
                        FROM accounts
                        WHERE serial_no LIKE ? OR first_name LIKE ? OR last_name LIKE ? OR identifier LIKE ?
                        ORDER BY id ASC
                        """
                : """
                        SELECT id, serial_no, first_name, last_name, identifier, role, birthdate
                        FROM accounts
                        ORDER BY id ASC
                        """;

        List<Account> list = new ArrayList<>();
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (hasFilter) {
                String pattern = "%" + query + "%";
                for (int i = 1; i <= 4; i++)
                    ps.setString(i, pattern);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next())
                    list.add(mapAccount(rs));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to query accounts", e);
        }
        return list;
    }

    /**
     * Returns total, admin, and user account counts:
     * {@code [total, admins, users]}.
     */
    public static int[] getAccountCounts() {
        String sql = """
                SELECT COUNT(*) AS total,
                       COALESCE(SUM(CASE WHEN role = 'ADMIN' THEN 1 ELSE 0 END), 0) AS admins,
                       COALESCE(SUM(CASE WHEN role = 'USER' THEN 1 ELSE 0 END), 0) AS users
                FROM accounts
                """;
        try (Connection conn = connect();
                Statement st = conn.createStatement();
                ResultSet rs = st.executeQuery(sql)) {
            if (rs.next()) {
                return new int[] { rs.getInt("total"), rs.getInt("admins"), rs.getInt("users") };
            }
            return new int[] { 0, 0, 0 };
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to count accounts", e);
        }
    }

    /**
     * Deletes an account and, through the foreign-key cascade, all of its
     * bookings. Refuses to remove the last remaining admin so the system
     * always keeps at least one administrator login. The seats-sold counters
     * of movies booked by this account are recomputed after the cascade.
     *
     * @throws IllegalArgumentException if the account does not exist or is the
     *                                  last remaining admin
     */
    public static void deleteAccount(int accountId) {
        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            try {
                String role = null;
                try (PreparedStatement ps = conn.prepareStatement("SELECT role FROM accounts WHERE id = ?")) {
                    ps.setInt(1, accountId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalArgumentException("This account no longer exists.");
                        }
                        role = rs.getString(1);
                    }
                }
                if (ROLE_ADMIN.equals(role) && countAccountsByRole(conn, ROLE_ADMIN) <= 1) {
                    throw new IllegalArgumentException(
                            "This is the last admin account. Create another admin before deleting it.");
                }

                // Movies whose seats-sold counters must be recomputed after the cascade
                List<Integer> affectedMovies = new ArrayList<>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT DISTINCT movie_id FROM bookings WHERE account_id = ?")) {
                    ps.setInt(1, accountId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            affectedMovies.add(rs.getInt(1));
                        }
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM accounts WHERE id = ?")) {
                    ps.setInt(1, accountId);
                    ps.executeUpdate();
                }

                for (int movieId : affectedMovies) {
                    syncSeatsSold(conn, movieId);
                }
                conn.commit();
            } catch (RuntimeException | SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete account", e);
        }
    }

    private static String generateSerialNo(Connection conn, String role) throws SQLException {
        String prefix = ROLE_ADMIN.equals(role) ? "ADM" : "USR";
        int max = 0;
        try (PreparedStatement ps = conn.prepareStatement("SELECT serial_no FROM accounts WHERE serial_no LIKE ?")) {
            ps.setString(1, prefix + "-%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String s = rs.getString(1);
                    int dash = s.indexOf('-');
                    if (dash >= 0 && dash + 1 < s.length()) {
                        try {
                            int num = Integer.parseInt(s.substring(dash + 1));
                            if (num > max)
                                max = num;
                        } catch (NumberFormatException ignored) {
                            // Ignore manually formatted serials
                        }
                    }
                }
            }
        }
        return String.format("%s-%05d", prefix, max + 1);
    }

    private static Account mapAccount(ResultSet rs) throws SQLException {
        return new Account(
                rs.getInt("id"),
                rs.getString("serial_no"),
                rs.getString("first_name"),
                rs.getString("last_name"),
                rs.getString("identifier"),
                rs.getString("role"),
                parseBirthDate(rs.getString("birthdate")));
    }

    private static LocalDate parseBirthDate(String raw) {
        if (raw == null || raw.isBlank())
            return null;
        try {
            return LocalDate.parse(raw.trim());
        } catch (RuntimeException e) {
            return null;
        }
    }

    // =========================================================================
    // Movies & Schedule
    // =========================================================================

    public static Movie addMovie(
            String title,
            String description,
            String posterPath,
            String format,
            String hall,
            String showDate,
            String showTime,
            double price,
            boolean comingSoon) {
        return addMovie(title, description, posterPath, format, hall, showDate, showTime,
                price, comingSoon, "", "");
    }

    public static Movie addMovie(
            String title,
            String description,
            String posterPath,
            String format,
            String hall,
            String showDate,
            String showTime,
            double price,
            boolean comingSoon,
            String openDate,
            String openTime) {
        String sql = """
                INSERT INTO movies
                    (title, description, poster_path, format, hall, show_date, show_time,
                     price, is_coming_soon, blocked_seats, open_date, open_time)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, '', ?, ?)
                """;
        String cleanTitle = title.trim();
        String cleanDesc = description == null ? "" : description.trim();
        String cleanPoster = posterPath == null ? "" : posterPath.trim();
        String cleanDate = comingSoon || showDate == null ? "" : showDate.trim();
        String cleanTime = comingSoon || showTime == null ? "" : showTime.trim();
        String cleanOpenDate = openDate == null ? "" : openDate.trim();
        String cleanOpenTime = openTime == null ? "" : openTime.trim();

        try (Connection conn = connect();
                PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, cleanTitle);
            ps.setString(2, cleanDesc);
            ps.setString(3, cleanPoster);
            ps.setString(4, format);
            ps.setString(5, hall);
            ps.setString(6, cleanDate);
            ps.setString(7, cleanTime);
            ps.setDouble(8, price);
            ps.setInt(9, comingSoon ? 1 : 0);
            ps.setString(10, cleanOpenDate);
            ps.setString(11, cleanOpenTime);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                int id = keys.next() ? keys.getInt(1) : 0;
                // The rating is copied from the registered movie when the schedule is linked to it
                return new Movie(id, cleanTitle, cleanDesc, cleanPoster, format, hall,
                        cleanDate, cleanTime, price, comingSoon, 0, "", cleanOpenDate, cleanOpenTime);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to add movie", e);
        }
    }

    public static void updateMovie(
            int id,
            String title,
            String description,
            String posterPath,
            String format,
            String hall,
            String showDate,
            String showTime,
            double price,
            boolean comingSoon) {
        updateMovie(id, title, description, posterPath, format, hall, showDate, showTime,
                price, comingSoon, "", "");
    }

    public static void updateMovie(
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
            String openDate,
            String openTime) {
        String sql = """
                UPDATE movies
                SET title = ?, description = ?, poster_path = ?, format = ?, hall = ?,
                    show_date = ?, show_time = ?, price = ?, is_coming_soon = ?,
                    open_date = ?, open_time = ?
                WHERE id = ?
                """;
        String cleanDate = comingSoon || showDate == null ? "" : showDate.trim();
        String cleanTime = comingSoon || showTime == null ? "" : showTime.trim();
        String cleanOpenDate = openDate == null ? "" : openDate.trim();
        String cleanOpenTime = openTime == null ? "" : openTime.trim();

        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, title.trim());
            ps.setString(2, description == null ? "" : description.trim());
            ps.setString(3, posterPath == null ? "" : posterPath.trim());
            ps.setString(4, format);
            ps.setString(5, hall);
            ps.setString(6, cleanDate);
            ps.setString(7, cleanTime);
            ps.setDouble(8, price);
            ps.setInt(9, comingSoon ? 1 : 0);
            ps.setString(10, cleanOpenDate);
            ps.setString(11, cleanOpenTime);
            ps.setInt(12, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update movie", e);
        }
    }

    public static void deleteMovie(int id) {
        try (Connection conn = connect();
                PreparedStatement ps = conn.prepareStatement("DELETE FROM movies WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete movie", e);
        }
    }

    public static List<Movie> getAllMovies() {
        String sql = """
                SELECT id, title, description, poster_path, format, hall,
                       show_date, show_time, price, is_coming_soon, seats_sold,
                       blocked_seats, open_date, open_time, rating
                FROM movies
                ORDER BY is_coming_soon ASC, show_date ASC, show_time ASC, id DESC
                """;
        List<Movie> list = new ArrayList<>();
        try (Connection conn = connect();
                Statement st = conn.createStatement();
                ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new Movie(
                        rs.getInt("id"),
                        rs.getString("title"),
                        rs.getString("description"),
                        rs.getString("poster_path"),
                        rs.getString("format"),
                        rs.getString("hall"),
                        rs.getString("show_date"),
                        rs.getString("show_time"),
                        rs.getDouble("price"),
                        rs.getInt("is_coming_soon") == 1,
                        rs.getInt("seats_sold"),
                        nonNull(rs.getString("blocked_seats")),
                        nonNull(rs.getString("open_date")),
                        nonNull(rs.getString("open_time")),
                        Rating.parse(rs.getString("rating"))));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load movies", e);
        }
        return list;
    }

    /**
     * Returns uppercase seat codes (e.g., {@code "B4"}) marked blocked by an admin
     * for {@code movieId}.
     */
    public static Set<String> getBlockedSeats(int movieId) {
        if (movieId <= 0)
            return Set.of();
        try (Connection conn = connect()) {
            return loadBlockedSeats(conn, movieId);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load blocked seats", e);
        }
    }

    /**
     * Replaces the admin-blocked seats set for {@code movieId} with a cleanly
     * sorted list.
     */
    public static void updateBlockedSeats(int movieId, Collection<String> blockedSeats) {
        if (movieId <= 0)
            return;
        List<String> clean = new ArrayList<>();
        if (blockedSeats != null) {
            Set<String> dedup = new HashSet<>();
            for (String s : blockedSeats) {
                if (s == null)
                    continue;
                String code = s.trim().toUpperCase(Locale.ROOT);
                if (!code.isEmpty() && dedup.add(code)) {
                    clean.add(code);
                }
            }
        }
        clean.sort(SEAT_CODE_ORDER);
        String serialized = String.join(", ", clean);

        try (Connection conn = connect();
                PreparedStatement ps = conn.prepareStatement("UPDATE movies SET blocked_seats = ? WHERE id = ?")) {
            ps.setString(1, serialized);
            ps.setInt(2, movieId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update blocked seats", e);
        }
    }

    public static Set<String> parseSeatCodes(String raw) {
        Set<String> out = new HashSet<>();
        parseSeatCodesInto(raw, out);
        return out;
    }

    public static boolean isMovieComingSoon(Movie movie) {
        return isMovieComingSoonAt(movie, LocalDateTime.now());
    }

    public static boolean isMovieComingSoonAt(Movie movie, LocalDateTime now) {
        if (movie == null)
            return true;
        if (movie.comingSoon() || movie.showDate().isBlank() || movie.showTime().isBlank()) {
            return true;
        }
        LocalDateTime openAt = parseOpenDateTime(movie.openDate(), movie.openTime());
        return openAt != null && now.isBefore(openAt);
    }

    /**
     * A schedule has ended once its show date and time is at or before now.
     * Coming-soon schedules and schedules without a show date never count as ended.
     */
    public static boolean isMovieEnded(Movie movie) {
        return isMovieEndedAt(movie, LocalDateTime.now());
    }

    public static boolean isMovieEndedAt(Movie movie, LocalDateTime now) {
        if (movie == null || movie.comingSoon()) {
            return false;
        }
        return hasShowStarted(movie.showDate(), movie.showTime(), now);
    }

    /** Parses a show date and time pair, or returns {@code null} when blank or malformed. */
    public static LocalDateTime parseShowDateTime(String showDate, String showTime) {
        String d = showDate == null ? "" : showDate.trim();
        String t = showTime == null ? "" : showTime.trim();
        if (d.isEmpty() || t.isEmpty()) {
            return null;
        }
        try {
            return LocalDateTime.of(LocalDate.parse(d), LocalTime.parse(t));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static boolean hasShowStarted(String showDate, String showTime, LocalDateTime now) {
        LocalDateTime showAt = parseShowDateTime(showDate, showTime);
        return showAt != null && !showAt.isAfter(now);
    }

    public static LocalDateTime parseOpenDateTime(String openDate, String openTime) {
        String d = openDate == null ? "" : openDate.trim();
        String t = openTime == null ? "" : openTime.trim();
        if (d.isEmpty() && t.isEmpty())
            return null;
        try {
            LocalDate date = d.isEmpty() ? LocalDate.now() : LocalDate.parse(d);
            LocalTime time = t.isEmpty() ? LocalTime.MIDNIGHT : LocalTime.parse(t);
            return LocalDateTime.of(date, time);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static String releaseStatusLabel(Movie movie) {
        if (movie == null || movie.comingSoon() || movie.showDate().isBlank() || movie.showTime().isBlank()) {
            return "Coming Soon";
        }
        if (isMovieEnded(movie)) {
            return "Ended";
        }
        LocalDateTime openAt = parseOpenDateTime(movie.openDate(), movie.openTime());
        if (openAt != null && LocalDateTime.now().isBefore(openAt)) {
            return "Opens " + openAt.format(DateTimeFormatter.ofPattern("MMM d, HH:mm"));
        }
        return "Now Showing";
    }

    private static String nonNull(String s) {
        return s == null ? "" : s;
    }

    // =========================================================================
    // Bookings & Sales
    // =========================================================================

    public static List<Booking> getBookings(
            String status,
            String codeFilter,
            Integer day,
            Integer month,
            Integer year) {
        StringBuilder sql = new StringBuilder("""
                SELECT b.id, b.code, b.account_id, a.serial_no,
                       (a.first_name || ' ' || a.last_name) AS customer_name,
                       b.movie_id, m.title AS movie_title, m.show_date, m.show_time, m.hall, m.format,
                       b.seats, b.ticket_types, b.seat_count, b.snacks,
                       b.discount, b.total, b.payment_method, b.payment_fee,
                       b.status, b.sold_at
                FROM bookings b
                JOIN accounts a ON a.id = b.account_id
                JOIN movies m   ON m.id = b.movie_id
                WHERE b.status = ?
                """);
        boolean hasCode = codeFilter != null && !codeFilter.isBlank();
        if (hasCode) {
            sql.append(" AND b.code LIKE ? ");
        }
        sql.append(" ORDER BY b.sold_at DESC, b.id DESC");

        List<Booking> list = new ArrayList<>();
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            ps.setString(1, status);
            if (hasCode) {
                ps.setString(2, "%" + codeFilter.trim() + "%");
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Booking b = mapBooking(rs);
                    if (matchesDateFilter(b.soldAt(), day, month, year)) {
                        list.add(b);
                    }
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load bookings", e);
        }
        return list;
    }

    /**
     * Returns the set of uppercase seat codes (e.g., {@code "A5"}) already reserved
     * for {@code movieId} by non-cancelled bookings ({@code QUEUED} or
     * {@code PAID}).
     */
    public static Set<String> getTakenSeats(int movieId) {
        if (movieId <= 0)
            return Set.of();
        try (Connection conn = connect()) {
            return loadTakenSeats(conn, movieId);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load taken seats", e);
        }
    }

    public static List<Booking> getBookingsByAccount(int accountId) {
        String sql = """
                SELECT b.id, b.code, b.account_id, a.serial_no,
                       (a.first_name || ' ' || a.last_name) AS customer_name,
                       b.movie_id, m.title AS movie_title, m.show_date, m.show_time, m.hall, m.format,
                       b.seats, b.ticket_types, b.seat_count, b.snacks,
                       b.discount, b.total, b.payment_method, b.payment_fee,
                       b.status, b.sold_at
                FROM bookings b
                JOIN accounts a ON a.id = b.account_id
                JOIN movies m   ON m.id = b.movie_id
                WHERE b.account_id = ?
                ORDER BY b.sold_at DESC, b.id DESC
                """;
        List<Booking> list = new ArrayList<>();
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, accountId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next())
                    list.add(mapBooking(rs));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load account bookings", e);
        }
        return list;
    }

    /**
     * Inserts a booking inside a transaction, rejects conflicting seats, generates
     * a sequential {@code LMN-XXXXX} code, and updates {@code movies.seats_sold}.
     * Rejects the booking when the showing has already started or when the
     * account is too young for the movie's rating.
     */
    public static Booking createBooking(
            int accountId,
            int movieId,
            String seats,
            String ticketTypes,
            int seatCount,
            String snacks,
            double discount,
            double total,
            String paymentMethod,
            double paymentFee,
            String status) {
        String cleanSeats = seats == null ? "" : seats.trim();
        String cleanTypes = ticketTypes == null ? "" : ticketTypes.trim();
        String cleanSnacks = snacks == null ? "" : snacks.trim();
        String cleanMethod = paymentMethod == null ? "" : paymentMethod.trim();
        String finalStatus = (status == null || status.isBlank()) ? BOOKING_PAID : status;

        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            try {
                if (hasShowingStarted(conn, movieId)) {
                    throw new IllegalStateException("This showing has already started.");
                }
                requireAgeAllowed(conn, accountId, movieId);

                Set<String> alreadyTaken = loadTakenSeats(conn, movieId);
                Set<String> blocked = loadBlockedSeats(conn, movieId);
                for (String part : cleanSeats.split(",")) {
                    String code = part.trim().toUpperCase(Locale.ROOT);
                    if (code.isEmpty())
                        continue;
                    if (blocked.contains(code)) {
                        throw new IllegalStateException("Seat " + code + " is blocked by administration.");
                    }
                    if (alreadyTaken.contains(code)) {
                        throw new IllegalStateException("Seat " + code + " was just booked by someone else.");
                    }
                }

                String bookingCode = generateBookingCode(conn);
                String insertSql = """
                        INSERT INTO bookings
                            (code, account_id, movie_id, seats, ticket_types, seat_count,
                             snacks, discount, total, payment_method, payment_fee, status)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """;
                int bookingId;
                try (PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, bookingCode);
                    ps.setInt(2, accountId);
                    ps.setInt(3, movieId);
                    ps.setString(4, cleanSeats);
                    ps.setString(5, cleanTypes);
                    ps.setInt(6, Math.max(1, seatCount));
                    ps.setString(7, cleanSnacks);
                    ps.setDouble(8, discount);
                    ps.setDouble(9, total);
                    ps.setString(10, cleanMethod);
                    ps.setDouble(11, paymentFee);
                    ps.setString(12, finalStatus);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        bookingId = keys.next() ? keys.getInt(1) : 0;
                    }
                }

                syncSeatsSold(conn, movieId);
                Booking created = findBookingById(conn, bookingId);
                conn.commit();
                return created;
            } catch (RuntimeException | SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to create booking", e);
        }
    }

    /** True when the movie's show date and time is at or before now (booking closes at start time). */
    private static boolean hasShowingStarted(Connection conn, int movieId) throws SQLException {
        String sql = "SELECT show_date, show_time, is_coming_soon FROM movies WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, movieId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next())
                    return false;
                if (rs.getInt("is_coming_soon") == 1)
                    return false;
                return hasShowStarted(
                        nonNull(rs.getString("show_date")),
                        nonNull(rs.getString("show_time")),
                        LocalDateTime.now());
            }
        }
    }

    /** Rejects the booking when the account's age does not meet the movie's rating. */
    private static void requireAgeAllowed(Connection conn, int accountId, int movieId) throws SQLException {
        Rating rating = Rating.G;
        try (PreparedStatement ps = conn.prepareStatement("SELECT rating FROM movies WHERE id = ?")) {
            ps.setInt(1, movieId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    rating = Rating.parse(rs.getString(1));
                }
            }
        }
        if (!rating.isRestricted())
            return;

        LocalDate birthDate = null;
        try (PreparedStatement ps = conn.prepareStatement("SELECT birthdate FROM accounts WHERE id = ?")) {
            ps.setInt(1, accountId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    birthDate = parseBirthDate(rs.getString(1));
                }
            }
        }
        if (birthDate == null) {
            throw new IllegalStateException("This movie is rated " + rating.code()
                    + ". Your account has no birthdate on file, so it cannot book this movie. Please ask the staff for help.");
        }
        if (!rating.allows(birthDate, LocalDate.now())) {
            throw new IllegalStateException("This movie is rated " + rating.code()
                    + ". Viewers must be " + rating.minAge() + " or older.");
        }
    }

    private static Set<String> loadTakenSeats(Connection conn, int movieId) throws SQLException {
        Set<String> taken = new HashSet<>();
        String sql = "SELECT seats FROM bookings WHERE movie_id = ? AND status IN (?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, movieId);
            ps.setString(2, BOOKING_QUEUED);
            ps.setString(3, BOOKING_PAID);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    parseSeatCodesInto(rs.getString("seats"), taken);
                }
            }
        }
        return taken;
    }

    private static Set<String> loadBlockedSeats(Connection conn, int movieId) throws SQLException {
        Set<String> blocked = new HashSet<>();
        String sql = "SELECT blocked_seats FROM movies WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, movieId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    parseSeatCodesInto(rs.getString("blocked_seats"), blocked);
                }
            }
        }
        return blocked;
    }

    private static void parseSeatCodesInto(String raw, Set<String> out) {
        if (raw == null || raw.isBlank())
            return;
        for (String part : raw.split(",")) {
            String code = part.trim().toUpperCase(Locale.ROOT);
            if (!code.isEmpty())
                out.add(code);
        }
    }

    private static final Comparator<String> SEAT_CODE_ORDER = (a, b) -> {
        int rowCmp = Character.compare(a.charAt(0), b.charAt(0));
        if (rowCmp != 0)
            return rowCmp;
        int colA = 0, colB = 0;
        try {
            colA = Integer.parseInt(a.substring(1));
        } catch (NumberFormatException ignored) {
        }
        try {
            colB = Integer.parseInt(b.substring(1));
        } catch (NumberFormatException ignored) {
        }
        return Integer.compare(colA, colB);
    };

    private static String generateBookingCode(Connection conn) throws SQLException {
        int max = 0;
        try (PreparedStatement ps = conn.prepareStatement("SELECT code FROM bookings WHERE code LIKE 'LMN-%'")) {
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String c = rs.getString(1);
                    int dash = c.indexOf('-');
                    if (dash >= 0 && dash + 1 < c.length()) {
                        try {
                            int num = Integer.parseInt(c.substring(dash + 1));
                            if (num > max)
                                max = num;
                        } catch (NumberFormatException ignored) {
                            // Ignore non-numeric custom codes
                        }
                    }
                }
            }
        }
        return String.format("LMN-%05d", max + 1);
    }

    private static void syncSeatsSold(Connection conn, int movieId) throws SQLException {
        String sql = """
                UPDATE movies
                SET seats_sold = COALESCE(
                    (SELECT SUM(seat_count) FROM bookings WHERE movie_id = ? AND status = ?),
                    0
                )
                WHERE id = ?
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, movieId);
            ps.setString(2, BOOKING_PAID);
            ps.setInt(3, movieId);
            ps.executeUpdate();
        }
    }

    private static Booking findBookingById(Connection conn, int bookingId) throws SQLException {
        String sql = """
                SELECT b.id, b.code, b.account_id, a.serial_no,
                       (a.first_name || ' ' || a.last_name) AS customer_name,
                       b.movie_id, m.title AS movie_title, m.show_date, m.show_time, m.hall, m.format,
                       b.seats, b.ticket_types, b.seat_count, b.snacks,
                       b.discount, b.total, b.payment_method, b.payment_fee,
                       b.status, b.sold_at
                FROM bookings b
                JOIN accounts a ON a.id = b.account_id
                JOIN movies m   ON m.id = b.movie_id
                WHERE b.id = ?
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, bookingId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapBooking(rs) : null;
            }
        }
    }

    public static void updateBookingStatus(int bookingId, String newStatus) {
        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            try {
                int movieId = 0;
                try (PreparedStatement lookup = conn.prepareStatement("SELECT movie_id FROM bookings WHERE id = ?")) {
                    lookup.setInt(1, bookingId);
                    try (ResultSet rs = lookup.executeQuery()) {
                        if (rs.next())
                            movieId = rs.getInt(1);
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE bookings SET status = ?, sold_at = datetime('now', 'localtime') WHERE id = ?")) {
                    ps.setString(1, newStatus);
                    ps.setInt(2, bookingId);
                    ps.executeUpdate();
                }
                if (movieId > 0) {
                    syncSeatsSold(conn, movieId);
                }
                conn.commit();
            } catch (RuntimeException | SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update booking status", e);
        }
    }

    public static SalesSummary getSalesSummary() {
        List<Booking> paid = getBookings(BOOKING_PAID, null, null, null, null);
        LocalDate now = LocalDate.now();
        LocalDate weekStart = now.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(6);

        int tTickets = 0, wTickets = 0, mTickets = 0, yTickets = 0;
        double tRev = 0, wRev = 0, mRev = 0, yRev = 0;
        double tDisc = 0, wDisc = 0, mDisc = 0, yDisc = 0;

        for (Booking b : paid) {
            LocalDate d = parseSoldDate(b.soldAt());
            if (d == null)
                continue;
            if (d.equals(now)) {
                tTickets += b.seatCount();
                tRev += b.total();
                tDisc += b.discount();
            }
            if (!d.isBefore(weekStart) && !d.isAfter(weekEnd)) {
                wTickets += b.seatCount();
                wRev += b.total();
                wDisc += b.discount();
            }
            if (d.getYear() == now.getYear() && d.getMonth() == now.getMonth()) {
                mTickets += b.seatCount();
                mRev += b.total();
                mDisc += b.discount();
            }
            if (d.getYear() == now.getYear()) {
                yTickets += b.seatCount();
                yRev += b.total();
                yDisc += b.discount();
            }
        }

        return new SalesSummary(
                new PeriodStats(tTickets, tRev, tDisc),
                new PeriodStats(wTickets, wRev, wDisc),
                new PeriodStats(mTickets, mRev, mDisc),
                new PeriodStats(yTickets, yRev, yDisc));
    }

    private static Booking mapBooking(ResultSet rs) throws SQLException {
        return new Booking(
                rs.getInt("id"),
                rs.getString("code"),
                rs.getInt("account_id"),
                rs.getString("serial_no"),
                rs.getString("customer_name"),
                rs.getInt("movie_id"),
                rs.getString("movie_title"),
                rs.getString("show_date"),
                rs.getString("show_time"),
                rs.getString("hall"),
                rs.getString("format"),
                rs.getString("seats"),
                rs.getString("ticket_types"),
                rs.getInt("seat_count"),
                rs.getString("snacks"),
                rs.getDouble("discount"),
                rs.getDouble("total"),
                rs.getString("payment_method"),
                rs.getDouble("payment_fee"),
                rs.getString("status"),
                rs.getString("sold_at"));
    }

    private static boolean matchesDateFilter(String soldAt, Integer day, Integer month, Integer year) {
        if (day == null && month == null && year == null)
            return true;
        LocalDate d = parseSoldDate(soldAt);
        if (d == null)
            return false;
        if (day != null && d.getDayOfMonth() != day)
            return false;
        if (month != null && d.getMonthValue() != month)
            return false;
        if (year != null && d.getYear() != year)
            return false;
        return true;
    }

    private static LocalDate parseSoldDate(String soldAt) {
        if (soldAt == null || soldAt.length() < 10)
            return null;
        try {
            return LocalDate.parse(soldAt.substring(0, 10));
        } catch (RuntimeException e) {
            return null;
        }
    }

    // =========================================================================
    // Password Hashing (PBKDF2WithHmacSHA256)
    // =========================================================================

    private static String hashPassword(char[] password) {
        byte[] salt = new byte[16];
        RNG.nextBytes(salt);
        byte[] hash = pbkdf2(password, salt);
        Base64.Encoder enc = Base64.getEncoder();
        return enc.encodeToString(salt) + ":" + enc.encodeToString(hash);
    }

    private static boolean verifyPassword(char[] password, String stored) {
        if (stored == null)
            return false;
        int sep = stored.indexOf(':');
        if (sep <= 0)
            return false;
        try {
            Base64.Decoder dec = Base64.getDecoder();
            byte[] salt = dec.decode(stored.substring(0, sep));
            byte[] expected = dec.decode(stored.substring(sep + 1));
            byte[] actual = pbkdf2(password, salt);
            return MessageDigest.isEqual(expected, actual);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static byte[] pbkdf2(char[] password, byte[] salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password, salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS);
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return skf.generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Password hashing unavailable", e);
        }
    }
}