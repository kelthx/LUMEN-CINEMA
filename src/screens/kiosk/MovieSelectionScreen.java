package screens.kiosk;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatLineBorder;
import db.Database;
import model.Account;
import model.Movie;
import model.Rating;
import utils.Posters;
import utils.Pricing;
import utils.Theme;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Movie Selection screen — shown after "Buy Tickets" on HomeScreen.
 * Loads movies from SQLite and splits them across two tabs: "Now Showing"
 * (movies with a show date) and "Coming Soon" (movies without one). Each movie
 * card has a 2:3 aspect-ratio poster. An empty tab shows its own message.
 *
 * A movie with a show date whose ticket sales have not opened yet stays under
 * "Now Showing" with its button disabled until the open time.
 *
 * A schedule whose show date and time has passed is Ended and is hidden from
 * both tabs.
 *
 * Each card shows the movie's rating. When the signed-in customer is younger
 * than the rating allows (R-13, R-16, R-18), the button is disabled.
 *
 * Requires FlatLaf (com.formdev:flatlaf) and Java 17+.
 */
public class MovieSelectionScreen extends JFrame {

    private static final int POSTER_W = 160; // exact 2:3 aspect ratio (160 x 240)
    private static final int POSTER_H = 240;
    private static final int CARD_W = POSTER_W + 32; // 16px horizontal padding each side

    private static final String VIEW_EMPTY = "empty";
    private static final String VIEW_GRID = "grid";

    private final Account currentUser;
    private final CardLayout viewLayout = new CardLayout();
    private final JPanel viewPanel = new JPanel(viewLayout);
    private final JPanel movieGrid = new ScrollableWrapPanel(FlowLayout.CENTER, 16, 16);
    private final JScrollPane gridScroll = new JScrollPane(movieGrid);
    private final JLabel subtitleLabel = Theme.muted("Select a movie to book tickets");
    private final JLabel emptyHeading = Theme.muted("No Movies Screening");
    private final JLabel emptyHint = Theme.muted("Check back later or ask the staff.");
    private final TabButton nowShowingTab = new TabButton("Now Showing");
    private final TabButton comingSoonTab = new TabButton("Coming Soon");
    private final javax.swing.Timer releasePollTimer;

    private List<Movie> allMovies = List.of();
    private boolean comingSoonSelected = false;
    private String lastRenderedKey = "";

    public MovieSelectionScreen() {
        this(Database.getDefaultAccountByRole(Database.ROLE_USER));
    }

    public MovieSelectionScreen(Account currentUser) {
        super("Lumen Cinema \u2014 Movies");
        this.currentUser = currentUser;
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setContentPane(buildRoot());
        setSize(960, 680);
        setMinimumSize(new Dimension(640, 500));
        setLocationRelativeTo(null);
        Theme.fullscreen(this);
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

        emptyHeading.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: bold +4");
        emptyHeading.setHorizontalAlignment(SwingConstants.CENTER);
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
        gridScroll.setBorder(null);
        gridScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        gridScroll.getVerticalScrollBar().setUnitIncrement(16);

        viewPanel.add(emptyPanel, VIEW_EMPTY);
        viewPanel.add(gridScroll, VIEW_GRID);
        viewLayout.show(viewPanel, VIEW_EMPTY);

        var content = new JPanel(new BorderLayout());
        content.add(buildTabBar(), BorderLayout.NORTH);
        content.add(viewPanel, BorderLayout.CENTER);

        root.add(content, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildTopBar() {
        var bar = new JPanel(new BorderLayout(16, 0));
        bar.setBorder(new EmptyBorder(16, 24, 16, 24));

        var brand = new JLabel("LUMEN CINEMA");
        brand.putClientProperty(FlatClientProperties.STYLE,
                "foreground: " + Theme.ACCENT + "; font: bold");

        var left = new JPanel();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setOpaque(false);
        brand.setAlignmentX(Component.LEFT_ALIGNMENT);
        var heading = Theme.title("Movies");
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        subtitleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        left.add(brand);
        left.add(Box.createVerticalStrut(2));
        left.add(heading);
        left.add(Box.createVerticalStrut(2));
        left.add(subtitleLabel);

        var refresh = Theme.padded(new JButton("Refresh"));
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

    private JPanel buildTabBar() {
        nowShowingTab.addActionListener(e -> selectTab(false));
        comingSoonTab.addActionListener(e -> selectTab(true));

        var tabs = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        tabs.setBorder(new EmptyBorder(12, 0, 0, 0));
        tabs.add(nowShowingTab);
        tabs.add(comingSoonTab);
        return tabs;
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
            sb.append(m.hashCode()).append(':')
                    .append(Database.isMovieComingSoon(m)).append(':')
                    .append(Database.isMovieEnded(m)).append('|');
        }
        return sb.toString();
    }

    public void loadMovies(List<Movie> movies) {
        lastRenderedKey = computeRenderKey(movies);
        allMovies = movies == null ? List.of() : List.copyOf(movies);
        renderSelectedTab();
    }

    // =========================================================================
    // Tabs
    // =========================================================================

    private void selectTab(boolean comingSoon) {
        if (comingSoonSelected == comingSoon) return;
        comingSoonSelected = comingSoon;
        renderSelectedTab();
        gridScroll.getVerticalScrollBar().setValue(0);
    }

    private void renderSelectedTab() {
        nowShowingTab.setActive(!comingSoonSelected);
        comingSoonTab.setActive(comingSoonSelected);

        List<Movie> visible = allMovies.stream()
                .filter(m -> !Database.isMovieEnded(m))
                .filter(m -> hasShowDate(m) != comingSoonSelected)
                .toList();
        movieGrid.removeAll();

        int count = visible.size();
        String noun = count == 1 ? " movie" : " movies";
        subtitleLabel.setText(count + noun + (comingSoonSelected ? " coming soon" : " now showing"));

        if (visible.isEmpty()) {
            emptyHeading.setText(comingSoonSelected ? "No Upcoming Movies" : "No Movies Screening");
            emptyHint.setText("Check back later or ask the staff.");
            viewLayout.show(viewPanel, VIEW_EMPTY);
        } else {
            for (var m : visible) {
                movieGrid.add(buildMovieCard(m));
            }
            viewLayout.show(viewPanel, VIEW_GRID);
        }

        movieGrid.revalidate();
        movieGrid.repaint();
    }

    private static boolean hasShowDate(Movie m) {
        return !m.comingSoon() && !m.showDate().isBlank() && !m.showTime().isBlank();
    }

    /** True when the signed-in customer is old enough for the movie's rating. */
    private boolean isAgeAllowed(Movie m) {
        Rating rating = m.rating() == null ? Rating.G : m.rating();
        return rating.allows(currentUser == null ? null : currentUser.birthDate(), LocalDate.now());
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

        ImageIcon posterIcon = Posters.loadPosterIcon(m.posterPath(), POSTER_W, POSTER_H);
        if (posterIcon != null) {
            poster.setIcon(posterIcon);
        } else {
            poster.setOpaque(true);
            poster.setText("No Poster");
            poster.putClientProperty(FlatClientProperties.STYLE,
                    "background: #2D2D3A; foreground: $Label.disabledForeground; arc: " + Theme.ARC);
        }

        // ---- Metadata block -------------------------------------------------
        var titleLabel = new JLabel(m.title());
        titleLabel.putClientProperty(FlatClientProperties.STYLE, "font: bold +1");
        titleLabel.setToolTipText(m.title());

        var formatBadge = new JLabel(m.format());
        formatBadge.putClientProperty(FlatClientProperties.STYLE,
                "foreground: " + Theme.ACCENT + "; font: bold -1");

        var hallLabel = Theme.muted(m.hall());
        hallLabel.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: -1");

        Rating rating = m.rating() == null ? Rating.G : m.rating();
        var ratingLabel = Theme.muted("Rated " + rating.code());
        ratingLabel.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: bold -1");
        ratingLabel.setToolTipText(rating.description());

        boolean scheduled = hasShowDate(m);
        boolean open = !Database.isMovieComingSoon(m) && !Database.isMovieEnded(m);
        boolean ageOk = isAgeAllowed(m);
        boolean bookable = open && ageOk;
        var showtime = scheduled
                ? Theme.muted(m.showDate() + "  \u00B7  " + m.showTime())
                : Theme.muted("Date to be announced");
        showtime.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: -1");

        var info = new JPanel();
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        info.setOpaque(false);
        info.setBorder(new EmptyBorder(10, 0, 6, 0));
        for (var c : new JComponent[] { titleLabel, formatBadge, hallLabel, ratingLabel, showtime }) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            c.setMaximumSize(new Dimension(POSTER_W, c.getPreferredSize().height));
            info.add(c);
            info.add(Box.createVerticalStrut(3));
        }

        if (m.description() != null && !m.description().isBlank()) {
            var descLabel = Theme.muted(truncate(m.description(), 46));
            descLabel.putClientProperty(FlatClientProperties.STYLE,
                    "foreground: $Label.disabledForeground; font: -1");
            descLabel.setToolTipText(m.description());
            descLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            descLabel.setMaximumSize(new Dimension(POSTER_W, descLabel.getPreferredSize().height));
            info.add(Box.createVerticalStrut(2));
            info.add(descLabel);
        }

        // ---- Bottom price + action button ----------------------------------
        boolean priceTba = !scheduled && m.price() <= 0;
        var priceLabel = priceTba
                ? Theme.muted(Pricing.PESO + " TBA")
                : new JLabel(Pricing.money(m.price()));
        if (!priceTba) {
            priceLabel.putClientProperty(FlatClientProperties.STYLE, "font: bold");
        }
        priceLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        String buttonText;
        if (bookable) {
            buttonText = "Select";
        } else if (open) {
            buttonText = "Ages " + rating.minAge() + "+ only";
        } else if (scheduled) {
            buttonText = Database.releaseStatusLabel(m); // "Opens MMM d, HH:mm"
        } else {
            buttonText = "Coming Soon";
        }
        var select = new JButton(buttonText);
        select.putClientProperty(FlatClientProperties.STYLE,
                "background: " + Theme.ACCENT + "; foreground: #FFFFFF; margin: 8,0,8,0");
        select.setEnabled(bookable);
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
                UIManager.getColor("Component.borderColor"), 1, Theme.ARC));
        card.add(poster, BorderLayout.NORTH);
        card.add(info, BorderLayout.CENTER);
        card.add(bottom, BorderLayout.SOUTH);
        int cardH = Math.max(476, card.getPreferredSize().height);
        card.setPreferredSize(new Dimension(CARD_W, cardH));
        return card;
    }

    private static String truncate(String text, int maxLen) {
        String clean = text.replaceAll("\\s+", " ").trim();
        return clean.length() <= maxLen ? clean : clean.substring(0, maxLen - 1) + "\u2026";
    }

    // =========================================================================
    // Actions
    // =========================================================================

    private void onSelectMovie(Movie m) {
        if (Database.isMovieComingSoon(m) || Database.isMovieEnded(m)) {
            refreshFromDb();
            return;
        }
        if (!isAgeAllowed(m)) {
            Rating rating = m.rating() == null ? Rating.G : m.rating();
            JOptionPane.showMessageDialog(this,
                    "This movie is rated " + rating.code() + ". " + rating.description() + ".",
                    "Age Restricted", JOptionPane.INFORMATION_MESSAGE);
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
        Theme.install();
        SwingUtilities.invokeLater(() -> new MovieSelectionScreen().setVisible(true));
    }

    // =========================================================================
    // Underlined tab button
    // =========================================================================

    private static final class TabButton extends JButton {

        private static final int WIDTH = 220;
        private static final int HEIGHT = 48;
        private static final int UNDERLINE_H = 3;

        private boolean active;

        TabButton(String text) {
            super(text);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            putClientProperty(FlatClientProperties.STYLE, "font: bold +6");
            setPreferredSize(new Dimension(WIDTH, HEIGHT));
            getModel().addChangeListener(e -> updateTextColor());
            updateTextColor();
        }

        void setActive(boolean active) {
            this.active = active;
            updateTextColor();
            repaint();
        }

        private void updateTextColor() {
            String hex;
            if (getModel().isRollover()) {
                hex = Theme.ACCENT;
            } else {
                hex = active ? Theme.TEXT : Theme.TEXT_MUTED;
            }
            setForeground(Color.decode(hex));
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            g.setColor(active ? Color.decode(Theme.ACCENT) : UIManager.getColor("Component.borderColor"));
            g.fillRect(0, getHeight() - UNDERLINE_H, getWidth(), UNDERLINE_H);
        }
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