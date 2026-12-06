package screens.kiosk;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.ui.FlatLineBorder;
import db.Database;
import model.Account;
import model.Movie;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Movie Selection screen — shown after "Buy Tickets" on HomeScreen.
 * Loads scheduled and coming-soon movies from SQLite and displays each movie
 * card with a 2:3 aspect-ratio poster. When no movies exist, shows "No Movies
 * Screening".
 *
 * Requires FlatLaf (com.formdev:flatlaf) and Java 17+.
 */
public class MovieSelectionScreen extends JFrame {

    // ---- Shared style: copy this block into every screen -------------------
    static final String ACCENT = "#6366F1"; // indigo
    static final int ARC = 12; // corner radius
    static final int FIELD_PAD = 10; // vertical padding in inputs

    public static void installTheme() {
        FlatLaf.setGlobalExtraDefaults(Map.of("@accentColor", ACCENT));
        FlatDarkLaf.setup();
        UIManager.put("Component.arc", ARC);
        UIManager.put("Button.arc", ARC);
        UIManager.put("TextComponent.arc", ARC);
        UIManager.put("Component.focusWidth", 1);
    }

    static JLabel title(String text) {
        var l = new JLabel(text);
        l.putClientProperty(FlatClientProperties.STYLE, "font: bold +10");
        return l;
    }

    static JLabel muted(String text) {
        var l = new JLabel(text);
        l.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");
        return l;
    }

    static <T extends JComponent> T padded(T c) {
        c.putClientProperty(FlatClientProperties.STYLE,
                "margin: " + FIELD_PAD + ",12," + FIELD_PAD + ",12");
        return c;
    }
    // ------------------------------------------------------------------------

    private static final String PESO = "\u20B1";
    private static final int POSTER_W = 160; // exact 2:3 aspect ratio (160 x 240)
    private static final int POSTER_H = 240;
    private static final int CARD_W = POSTER_W + 32; // 16px horizontal padding each side

    private static final String VIEW_EMPTY = "empty";
    private static final String VIEW_GRID = "grid";

    private final Account currentUser;
    private final CardLayout viewLayout = new CardLayout();
    private final JPanel viewPanel = new JPanel(viewLayout);
    private final JPanel movieGrid = new ScrollableWrapPanel(FlowLayout.LEFT, 16, 16);
    private final JLabel subtitleLabel = muted("Select a movie to book tickets");
    private final javax.swing.Timer releasePollTimer;
    private String lastRenderedKey = "";

    public MovieSelectionScreen() {
        this(Database.getDefaultAccountByRole(Database.ROLE_USER));
    }

    public MovieSelectionScreen(Account currentUser) {
        super("Lumen Cinema \u2014 Now Showing");
        this.currentUser = currentUser;
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setContentPane(buildRoot());
        setSize(960, 680);
        setMinimumSize(new Dimension(640, 500));
        setLocationRelativeTo(null);
        refreshFromDb();

        this.releasePollTimer = new javax.swing.Timer(5000, e -> refreshIfChanged());
        this.releasePollTimer.setRepeats(true);
        this.releasePollTimer.start();
    }

    @Override
    public void dispose() {
        if (releasePollTimer != null) releasePollTimer.stop();
        super.dispose();
    }

    // =========================================================================
    // Root layout
    // =========================================================================

    private JPanel buildRoot() {
        var root = new JPanel(new BorderLayout());
        root.add(buildTopBar(), BorderLayout.NORTH);

        // ---- Empty state ------------------------------------------------
        var emptyIcon = new JLabel("\uD83C\uDFAC"); // 🎬
        emptyIcon.putClientProperty(FlatClientProperties.STYLE, "font: bold +24");
        emptyIcon.setHorizontalAlignment(SwingConstants.CENTER);

        var emptyHeading = muted("No Movies Screening");
        emptyHeading.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: bold +4");
        emptyHeading.setHorizontalAlignment(SwingConstants.CENTER);

        var emptyHint = muted("Check back later or ask the staff.");
        emptyHint.setHorizontalAlignment(SwingConstants.CENTER);

        var emptyPanel = new JPanel(new GridBagLayout());
        var gc = new GridBagConstraints();
        gc.gridx = 0;
        gc.gridy = GridBagConstraints.RELATIVE;
        gc.insets = new Insets(6, 0, 6, 0);
        emptyPanel.add(emptyIcon, gc);
        emptyPanel.add(emptyHeading, gc);
        emptyPanel.add(emptyHint, gc);

        // ---- Movie grid (wraps on resize) --------------------------------
        movieGrid.setBorder(new EmptyBorder(16, 24, 24, 24));
        var gridScroll = new JScrollPane(movieGrid);
        gridScroll.setBorder(null);
        gridScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        gridScroll.getVerticalScrollBar().setUnitIncrement(16);

        viewPanel.add(emptyPanel, VIEW_EMPTY);
        viewPanel.add(gridScroll, VIEW_GRID);
        viewLayout.show(viewPanel, VIEW_EMPTY);

        root.add(viewPanel, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildTopBar() {
        var bar = new JPanel(new BorderLayout(16, 0));
        bar.setBorder(new EmptyBorder(16, 24, 16, 24));

        var brand = new JLabel("LUMEN CINEMA");
        brand.putClientProperty(FlatClientProperties.STYLE,
                "foreground: " + ACCENT + "; font: bold");

        var left = new JPanel();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setOpaque(false);
        brand.setAlignmentX(Component.LEFT_ALIGNMENT);
        var heading = title("Now Showing");
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        subtitleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        left.add(brand);
        left.add(Box.createVerticalStrut(2));
        left.add(heading);
        left.add(Box.createVerticalStrut(2));
        left.add(subtitleLabel);

        var refresh = padded(new JButton("Refresh"));
        refresh.addActionListener(e -> refreshFromDb());

        var back = new JButton("\u2190 Back");
        back.putClientProperty(FlatClientProperties.BUTTON_TYPE, "borderless");
        back.addActionListener(e -> onBack());

        var actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(refresh);
        actions.add(back);

        bar.add(left, BorderLayout.WEST);
        bar.add(actions, BorderLayout.EAST);

        var wrapper = new JPanel(new BorderLayout());
        wrapper.add(bar, BorderLayout.CENTER);
        wrapper.add(new JSeparator(), BorderLayout.SOUTH);
        return wrapper;
    }

    // =========================================================================
    // Database loading
    // =========================================================================

    public void refreshFromDb() {
        loadMovies(Database.getAllMovies());
    }

    private void refreshIfChanged() {
        List<Movie> movies = Database.getAllMovies();
        String key = computeRenderKey(movies);
        if (!Objects.equals(key, lastRenderedKey)) {
            loadMovies(movies);
        }
    }

    private static String computeRenderKey(List<Movie> movies) {
        if (movies == null || movies.isEmpty()) return "";
        var sb = new StringBuilder();
        for (Movie m : movies) {
            sb.append(m.hashCode()).append(':').append(Database.isMovieComingSoon(m)).append('|');
        }
        return sb.toString();
    }

    public void loadMovies(List<Movie> movies) {
        lastRenderedKey = computeRenderKey(movies);
        movieGrid.removeAll();

        if (movies == null || movies.isEmpty()) {
            subtitleLabel.setText("No movies currently scheduled");
            viewLayout.show(viewPanel, VIEW_EMPTY);
        } else {
            int count = movies.size();
            subtitleLabel.setText(count + (count == 1 ? " movie available" : " movies available"));
            for (var m : movies) {
                movieGrid.add(buildMovieCard(m));
            }
            viewLayout.show(viewPanel, VIEW_GRID);
        }

        movieGrid.revalidate();
        movieGrid.repaint();
    }

    // =========================================================================
    // Movie card
    // =========================================================================

    private JPanel buildMovieCard(Movie m) {
        // ---- 2:3 Poster -----------------------------------------------------
        var poster = new JLabel();
        poster.setPreferredSize(new Dimension(POSTER_W, POSTER_H));
        poster.setMinimumSize(new Dimension(POSTER_W, POSTER_H));
        poster.setMaximumSize(new Dimension(POSTER_W, POSTER_H));
        poster.setHorizontalAlignment(SwingConstants.CENTER);
        poster.setVerticalAlignment(SwingConstants.CENTER);

        ImageIcon posterIcon = loadPosterIcon(m.posterPath(), POSTER_W, POSTER_H);
        if (posterIcon != null) {
            poster.setIcon(posterIcon);
        } else {
            poster.setOpaque(true);
            poster.setText("No Poster");
            poster.putClientProperty(FlatClientProperties.STYLE,
                    "background: #2D2D3A; foreground: $Label.disabledForeground; arc: " + ARC);
        }

        // ---- Metadata block -------------------------------------------------
        var titleLabel = new JLabel(m.title());
        titleLabel.putClientProperty(FlatClientProperties.STYLE, "font: bold +1");
        titleLabel.setToolTipText(m.title());

        var formatBadge = new JLabel(m.format());
        formatBadge.putClientProperty(FlatClientProperties.STYLE,
                "foreground: " + ACCENT + "; font: bold -1");

        var hallLabel = muted(m.hall());
        hallLabel.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: -1");

        boolean comingSoon = Database.isMovieComingSoon(m);
        var showtime = comingSoon
                ? muted("Coming Soon")
                : muted(m.showDate() + "  \u00B7  " + m.showTime());
        showtime.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: -1");

        var info = new JPanel();
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        info.setOpaque(false);
        info.setBorder(new EmptyBorder(10, 0, 6, 0));
        for (var c : new JComponent[] { titleLabel, formatBadge, hallLabel, showtime }) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            c.setMaximumSize(new Dimension(POSTER_W, c.getPreferredSize().height));
            info.add(c);
            info.add(Box.createVerticalStrut(3));
        }

        if (m.description() != null && !m.description().isBlank()) {
            var descLabel = muted(truncate(m.description(), 46));
            descLabel.putClientProperty(FlatClientProperties.STYLE,
                    "foreground: $Label.disabledForeground; font: -1");
            descLabel.setToolTipText(m.description());
            descLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            descLabel.setMaximumSize(new Dimension(POSTER_W, descLabel.getPreferredSize().height));
            info.add(Box.createVerticalStrut(2));
            info.add(descLabel);
        }

        // ---- Bottom price + action button ----------------------------------
        var priceLabel = (comingSoon && m.price() <= 0)
                ? muted(PESO + " TBA")
                : new JLabel(String.format("%s%.2f", PESO, m.price()));
        if (!(comingSoon && m.price() <= 0)) {
            priceLabel.putClientProperty(FlatClientProperties.STYLE, "font: bold");
        }
        priceLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        var select = new JButton(comingSoon ? "Coming Soon" : "Select");
        select.putClientProperty(FlatClientProperties.STYLE,
                "background: " + ACCENT + "; foreground: #FFFFFF; margin: 8,0,8,0");
        select.setEnabled(!comingSoon);
        select.addActionListener(e -> onSelectMovie(m));
        select.setAlignmentX(Component.LEFT_ALIGNMENT);
        select.setMaximumSize(new Dimension(Integer.MAX_VALUE, select.getPreferredSize().height));

        var bottom = new JPanel();
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        bottom.setOpaque(false);
        bottom.add(priceLabel);
        bottom.add(Box.createVerticalStrut(6));
        bottom.add(select);

        // ---- Card shell ----------------------------------------------------
        var card = new JPanel(new BorderLayout());
        card.setBorder(new FlatLineBorder(
                new Insets(16, 16, 16, 16),
                UIManager.getColor("Component.borderColor"), 1, ARC));
        card.add(poster, BorderLayout.NORTH);
        card.add(info, BorderLayout.CENTER);
        card.add(bottom, BorderLayout.SOUTH);
        int cardH = Math.max(456, card.getPreferredSize().height);
        card.setPreferredSize(new Dimension(CARD_W, cardH));
        return card;
    }

    /**
     * Loads and center-crops/scales a poster file into an exact 2:3 rounded
     * {@link ImageIcon}.
     */
    private static ImageIcon loadPosterIcon(String posterPath, int targetW, int targetH) {
        if (posterPath == null || posterPath.isBlank())
            return null;

        File file = resolvePosterFile(posterPath);
        if (file == null)
            return null;

        try {
            BufferedImage src = ImageIO.read(file);
            if (src == null)
                return null;

            double targetRatio = (double) targetW / targetH;
            double srcRatio = (double) src.getWidth() / src.getHeight();
            int sx = 0, sy = 0, sw = src.getWidth(), sh = src.getHeight();
            if (srcRatio > targetRatio) {
                sw = (int) Math.round(src.getHeight() * targetRatio);
                sx = (src.getWidth() - sw) / 2;
            } else if (srcRatio < targetRatio) {
                sh = (int) Math.round(src.getWidth() / targetRatio);
                sy = (src.getHeight() - sh) / 2;
            }

            BufferedImage scaled = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = scaled.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2.setClip(new RoundRectangle2D.Float(0, 0, targetW, targetH, ARC, ARC));
            g2.drawImage(src, 0, 0, targetW, targetH, sx, sy, sx + sw, sy + sh, null);
            g2.dispose();

            return new ImageIcon(scaled);
        } catch (IOException e) {
            return null;
        }
    }

    private static File resolvePosterFile(String posterPath) {
        File direct = new File(posterPath);
        if (direct.isFile())
            return direct;

        File inAssets = new File("src" + File.separator + "assets" + File.separator + "posters",
                direct.getName());
        return inAssets.isFile() ? inAssets : null;
    }

    private static String truncate(String text, int maxLen) {
        String clean = text.replaceAll("\\s+", " ").trim();
        return clean.length() <= maxLen ? clean : clean.substring(0, maxLen - 1) + "\u2026";
    }

    // =========================================================================
    // Actions
    // =========================================================================

    private void onSelectMovie(Movie m) {
        if (Database.isMovieComingSoon(m)) {
            refreshFromDb();
            return;
        }
        new BuyTicketsScreen(currentUser, m).setVisible(true);
        dispose();
    }

    private void onBack() {
        new HomeScreen(currentUser).setVisible(true);
        dispose();
    }

    // =========================================================================
    // Standalone visual test — loads current movies from cinema.db
    // =========================================================================

    public static void main(String[] args) {
        Database.init();
        installTheme();
        SwingUtilities.invokeLater(() -> new MovieSelectionScreen().setVisible(true));
    }

    // =========================================================================
    // Scrollable wrapping grid inside a JScrollPane
    // =========================================================================

    private static class ScrollableWrapPanel extends JPanel implements Scrollable {

        ScrollableWrapPanel(int align, int hgap, int vgap) {
            super(new WrapLayout(align, hgap, vgap));
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 64;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    private static class WrapLayout extends FlowLayout {

        WrapLayout(int align, int hgap, int vgap) {
            super(align, hgap, vgap);
        }

        @Override
        public Dimension preferredLayoutSize(Container target) {
            return layoutSize(target, true);
        }

        @Override
        public Dimension minimumLayoutSize(Container target) {
            return layoutSize(target, false);
        }

        private Dimension layoutSize(Container target, boolean preferred) {
            synchronized (target.getTreeLock()) {
                int targetWidth = target.getWidth();
                if (targetWidth == 0 && target.getParent() != null) {
                    targetWidth = target.getParent().getWidth();
                }
                if (targetWidth == 0)
                    targetWidth = Integer.MAX_VALUE;

                Insets insets = target.getInsets();
                int hgap = getHgap();
                int vgap = getVgap();
                int maxWidth = targetWidth - (insets.left + insets.right + hgap * 2);

                int width = 0, height = 0, rowWidth = 0, rowHeight = 0;

                for (int i = 0, n = target.getComponentCount(); i < n; i++) {
                    Component m = target.getComponent(i);
                    if (!m.isVisible())
                        continue;

                    Dimension d = preferred ? m.getPreferredSize() : m.getMinimumSize();

                    if (rowWidth + d.width > maxWidth && rowWidth > 0) {
                        width = Math.max(width, rowWidth);
                        height += rowHeight + vgap;
                        rowWidth = 0;
                        rowHeight = 0;
                    }
                    if (rowWidth != 0)
                        rowWidth += hgap;
                    rowWidth += d.width;
                    rowHeight = Math.max(rowHeight, d.height);
                }

                width = Math.max(width, rowWidth);
                height += rowHeight + insets.top + insets.bottom + vgap * 2;
                return new Dimension(width, height);
            }
        }
    }
}
