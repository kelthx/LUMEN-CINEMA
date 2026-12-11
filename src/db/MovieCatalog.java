package db;

import model.CatalogMovie;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Data access for registered movies. The {@code catalog} table holds the movie
 * details, while each row of the {@code movies} table is one schedule that
 * points back to it through {@code catalog_id}.
 */
public final class MovieCatalog {

    private static final String DB_URL = "jdbc:sqlite:cinema.db";

    private static boolean ready = false;

    private MovieCatalog() {
    }

    private static Connection open() throws SQLException {
        Connection conn = DriverManager.getConnection(DB_URL);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON");
            st.execute("PRAGMA busy_timeout = 5000");
        }
        return conn;
    }

    private static synchronized Connection connect() throws SQLException {
        if (!ready) {
            Database.init();
            try (Connection conn = open()) {
                createSchema(conn);
                registerOldSchedules(conn);
            }
            ready = true;
        }
        return open();
    }

    private static void createSchema(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("""
                    CREATE TABLE IF NOT EXISTS catalog (
                        id          INTEGER PRIMARY KEY AUTOINCREMENT,
                        title       TEXT NOT NULL UNIQUE COLLATE NOCASE,
                        description TEXT NOT NULL DEFAULT '',
                        poster_path TEXT NOT NULL DEFAULT ''
                    )
                    """);
        }

        boolean hasColumn = false;
        try (Statement st = conn.createStatement();
                ResultSet rs = st.executeQuery("PRAGMA table_info(movies)")) {
            while (rs.next()) {
                if ("catalog_id".equalsIgnoreCase(rs.getString("name"))) {
                    hasColumn = true;
                }
            }
        }
        if (!hasColumn) {
            try (Statement st = conn.createStatement()) {
                st.execute("ALTER TABLE movies ADD COLUMN catalog_id INTEGER");
            }
        }
    }

    /** Registers the movies of schedules that were created before the catalog existed. */
    private static void registerOldSchedules(Connection conn) throws SQLException {
        conn.setAutoCommit(false);
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("""
                    INSERT OR IGNORE INTO catalog (title, description, poster_path)
                    SELECT title, description, poster_path
                    FROM movies
                    WHERE catalog_id IS NULL
                    ORDER BY id
                    """);
            st.executeUpdate("""
                    UPDATE movies
                    SET catalog_id = (SELECT c.id FROM catalog c WHERE c.title = movies.title COLLATE NOCASE)
                    WHERE catalog_id IS NULL
                    """);
            st.executeUpdate("""
                    UPDATE movies
                    SET title       = (SELECT c.title FROM catalog c WHERE c.id = movies.catalog_id),
                        description = (SELECT c.description FROM catalog c WHERE c.id = movies.catalog_id),
                        poster_path = (SELECT c.poster_path FROM catalog c WHERE c.id = movies.catalog_id)
                    WHERE catalog_id IN (SELECT id FROM catalog)
                    """);
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    public static List<CatalogMovie> getAll() {
        String sql = """
                SELECT c.id, c.title, c.description, c.poster_path, COUNT(m.id) AS schedules
                FROM catalog c
                LEFT JOIN movies m ON m.catalog_id = c.id
                GROUP BY c.id, c.title, c.description, c.poster_path
                ORDER BY c.title COLLATE NOCASE
                """;
        List<CatalogMovie> list = new ArrayList<>();
        try (Connection conn = connect();
                Statement st = conn.createStatement();
                ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new CatalogMovie(
                        rs.getInt("id"),
                        rs.getString("title"),
                        rs.getString("description"),
                        rs.getString("poster_path"),
                        rs.getInt("schedules")));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load registered movies", e);
        }
        return list;
    }

    /** Returns true if another registered movie already uses this title. */
    public static boolean titleExists(String title, int ignoreId) {
        String sql = "SELECT 1 FROM catalog WHERE title = ? COLLATE NOCASE AND id <> ?";
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, title.trim());
            ps.setInt(2, ignoreId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to check movie title", e);
        }
    }

    public static void register(String title, String description, String posterPath) {
        String sql = "INSERT INTO catalog (title, description, poster_path) VALUES (?, ?, ?)";
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, title.trim());
            ps.setString(2, description.trim());
            ps.setString(3, posterPath);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to register movie", e);
        }
    }

    /** Updates a registered movie and every schedule that uses it. */
    public static void update(int id, String title, String description, String posterPath) {
        try (Connection conn = connect()) {
            conn.setAutoCommit(false);
            try {
                for (String sql : new String[] {
                        "UPDATE catalog SET title = ?, description = ?, poster_path = ? WHERE id = ?",
                        "UPDATE movies SET title = ?, description = ?, poster_path = ? WHERE catalog_id = ?" }) {
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setString(1, title.trim());
                        ps.setString(2, description.trim());
                        ps.setString(3, posterPath);
                        ps.setInt(4, id);
                        ps.executeUpdate();
                    }
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update movie", e);
        }
    }

    /** Deletes a registered movie. Returns false if it still has schedules. */
    public static boolean delete(int id) {
        String sql = """
                DELETE FROM catalog
                WHERE id = ? AND NOT EXISTS (SELECT 1 FROM movies WHERE catalog_id = ?)
                """;
        try (Connection conn = connect(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.setInt(2, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete movie", e);
        }
    }

    /** Returns the registered movie id of a schedule, or 0 if there is none. */
    public static int idForSchedule(int scheduleId) {
        try (Connection conn = connect();
                PreparedStatement ps = conn.prepareStatement("SELECT catalog_id FROM movies WHERE id = ?")) {
            ps.setInt(1, scheduleId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load schedule movie", e);
        }
    }

    public static void linkSchedule(int scheduleId, int catalogId) {
        try (Connection conn = connect();
                PreparedStatement ps = conn.prepareStatement("UPDATE movies SET catalog_id = ? WHERE id = ?")) {
            ps.setInt(1, catalogId);
            ps.setInt(2, scheduleId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to link schedule to movie", e);
        }
    }
}