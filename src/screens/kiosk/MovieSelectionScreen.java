package screens.kiosk;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.ui.FlatLineBorder;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.List;
import java.util.Map;

/**
 * Movie Selection screen — shown after "Buy Tickets" on HomeScreen.
 * Displays a scrollable, wrapping grid of now-showing movie cards.
 * When no movies are scheduled the screen shows an empty-state message.
 *
 * To populate: call {@link #loadMovies(List)} once your DB layer is ready.
 * Requires FlatLaf (com.formdev:flatlaf) and Java 17+.
 */
public class MovieSelectionScreen extends JFrame {

    // ---- Shared style: copy this block into every screen -------------------
    static final String ACCENT    = "#6366F1";   // indigo
    static final int    ARC       = 12;           // corner radius
    static final int    FIELD_PAD = 10;           // vertical padding in inputs

    static void installTheme() {
        FlatLaf.setGlobalExtraDefaults(Map.of("@accentColor", ACCENT));
        FlatDarkLaf.setup();
        UIManager.put("Component.arc",        ARC);
        UIManager.put("Button.arc",           ARC);
        UIManager.put("TextComponent.arc",    ARC);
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

    private static final String VIEW_EMPTY = "empty";
    private static final String VIEW_GRID  = "grid";

    private final CardLayout viewLayout = new CardLayout();
    private final JPanel     viewPanel  = new JPanel(viewLayout);
    private final JPanel     movieGrid  = new JPanel(new WrapLayout(FlowLayout.LEFT, 16, 16));

    public MovieSelectionScreen() {
        super("Lumen Cinema \u2014 Now Showing");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setContentPane(buildRoot());
        setSize(960, 640);
        setMinimumSize(new Dimension(640, 480));
        setLocationRelativeTo(null);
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
        emptyPanel.add(emptyIcon,    gc);
        emptyPanel.add(emptyHeading, gc);
        emptyPanel.add(emptyHint,    gc);

        // ---- Movie grid (wraps on resize) --------------------------------
        movieGrid.setBorder(new EmptyBorder(16, 24, 16, 24));
        var gridScroll = new JScrollPane(movieGrid);
        gridScroll.setBorder(null);
        gridScroll.getVerticalScrollBar().setUnitIncrement(16);

        viewPanel.add(emptyPanel, VIEW_EMPTY);
        viewPanel.add(gridScroll, VIEW_GRID);
        viewLayout.show(viewPanel, VIEW_EMPTY); // default: empty state

        root.add(viewPanel, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildTopBar() {
        var bar = new JPanel(new BorderLayout(16, 0));
        bar.setBorder(new EmptyBorder(16, 24, 16, 24));

        // Brand + screen heading stacked on the left
        var brand = new JLabel("LUMEN CINEMA");
        brand.putClientProperty(FlatClientProperties.STYLE,
                "foreground: " + ACCENT + "; font: bold");

        var left = new JPanel();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setOpaque(false);
        brand.setAlignmentX(Component.LEFT_ALIGNMENT);
        var heading = title("Now Showing");
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        left.add(brand);
        left.add(Box.createVerticalStrut(2));
        left.add(heading);

        // Back button on the right
        var back = new JButton("\u2190 Back");
        back.putClientProperty(FlatClientProperties.BUTTON_TYPE, "borderless");
        back.addActionListener(e -> onBack());

        bar.add(left, BorderLayout.WEST);
        bar.add(back, BorderLayout.EAST);

        // Wrap in a container so we can add a separator below
        var wrapper = new JPanel(new BorderLayout());
        wrapper.add(bar, BorderLayout.CENTER);
        wrapper.add(new JSeparator(), BorderLayout.SOUTH);
        return wrapper;
    }

    // =========================================================================
    // Public API — wire this up once the DB layer exists
    // =========================================================================

    /**
     * Populates (or clears) the movie grid.
     *
     * <p>Pass an empty or null list to show the empty state.
     * Pass the list of movies returned by your DB query to show the cards.</p>
     *
     * <p>TODO: replace {@link MovieData} with your actual model / DTO class
     * when the database layer is ready.</p>
     */
    public void loadMovies(List<MovieData> movies) {
        movieGrid.removeAll();

        if (movies == null || movies.isEmpty()) {
            viewLayout.show(viewPanel, VIEW_EMPTY);
        } else {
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

    private JPanel buildMovieCard(MovieData m) {
        // ---- Poster area (placeholder until real images are loaded) --------
        var poster = new JLabel();
        poster.setPreferredSize(new Dimension(140, 196));
        poster.setOpaque(true);
        poster.putClientProperty(FlatClientProperties.STYLE,
                "background: #2D2D3A; arc: " + ARC);
        poster.setHorizontalAlignment(SwingConstants.CENTER);
        // TODO: load real image when posterPath is available:
        //   poster.setIcon(new ImageIcon(m.posterPath()));

        // ---- Text details --------------------------------------------------
        var titleLabel = new JLabel(m.title());
        titleLabel.putClientProperty(FlatClientProperties.STYLE, "font: bold");

        var formatBadge = new JLabel(m.format());
        formatBadge.putClientProperty(FlatClientProperties.STYLE,
                "foreground: " + ACCENT + "; font: bold -1");

        // Show "Coming Soon" when date/time are blank
        boolean comingSoon = m.showDate().isBlank() || m.showTime().isBlank();
        var showtime = comingSoon
                ? muted("Coming Soon")
                : muted(m.showDate() + "  \u00B7  " + m.showTime()); // ·

        var priceLabel = comingSoon
                ? muted("\u20B1 TBA")
                : new JLabel("\u20B1 " + m.price());
        if (!comingSoon)
            priceLabel.putClientProperty(FlatClientProperties.STYLE, "font: bold");

        // ---- Select button (disabled for Coming Soon movies) ---------------
        var select = new JButton(comingSoon ? "Coming Soon" : "Select");
        select.putClientProperty(FlatClientProperties.STYLE,
                "background: " + ACCENT + "; foreground: #FFFFFF; margin: 8,0,8,0");
        select.setEnabled(!comingSoon);
        select.addActionListener(e -> onSelectMovie(m));

        // ---- Assemble info column ------------------------------------------
        var info = new JPanel();
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        info.setOpaque(false);
        info.setBorder(new EmptyBorder(10, 0, 0, 0));
        for (var c : new JComponent[]{ titleLabel, formatBadge, showtime, priceLabel }) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            info.add(c);
            info.add(Box.createVerticalStrut(4));
        }
        select.setAlignmentX(Component.LEFT_ALIGNMENT);
        select.setMaximumSize(new Dimension(Integer.MAX_VALUE, select.getPreferredSize().height));
        info.add(Box.createVerticalStrut(6));
        info.add(select);

        // ---- Card shell ----------------------------------------------------
        var card = new JPanel(new BorderLayout());
        card.setPreferredSize(new Dimension(172, 370));
        card.setBorder(new FlatLineBorder(
                new Insets(16, 16, 16, 16),
                UIManager.getColor("Component.borderColor"), 1, ARC));
        card.add(poster, BorderLayout.NORTH);
        card.add(info,   BorderLayout.CENTER);
        return card;
    }

    // =========================================================================
    // Actions
    // =========================================================================

    private void onSelectMovie(MovieData m) {
        // TODO: new SeatSelectorScreen(m).setVisible(true); dispose();
        System.out.println("Selected movie: " + m.title());
    }

    private void onBack() {
        new HomeScreen().setVisible(true);
        dispose();
    }

    // =========================================================================
    // Temporary data carrier — swap out for your DB model/entity when ready.
    // Field names intentionally match the AdminPanel "Add Movie" dialog.
    // =========================================================================

    /**
     * Lightweight placeholder DTO used until the real model layer is built.
     *
     * @param title      Movie title
     * @param format     "Regular" | "Large Screen Format" | "Director's Club"
     * @param showDate   "YYYY-MM-DD", or blank for Coming Soon
     * @param showTime   "HH:mm", or blank for Coming Soon
     * @param price      Numeric string, e.g. "250.00"
     * @param posterPath File / resource path to poster image, or null
     */
    public record MovieData(
            String title,
            String format,
            String showDate,
            String showTime,
            String price,
            String posterPath
    ) {}

    // =========================================================================
    // Standalone visual test — launches showing the empty state
    // =========================================================================

    public static void main(String[] args) {
        installTheme();
        SwingUtilities.invokeLater(() -> new MovieSelectionScreen().setVisible(true));
    }

    // =========================================================================
    // WrapLayout — FlowLayout that wraps correctly inside a JScrollPane.
    // Standard Swing FlowLayout ignores the viewport width; this one doesn't.
    // =========================================================================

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
                int targetWidth = target.getSize().width;
                if (targetWidth == 0) targetWidth = Integer.MAX_VALUE;

                Insets insets   = target.getInsets();
                int    hgap     = getHgap();
                int    vgap     = getVgap();
                int    maxWidth = targetWidth - (insets.left + insets.right + hgap * 2);

                int width = 0, height = 0, rowWidth = 0, rowHeight = 0;

                for (int i = 0, n = target.getComponentCount(); i < n; i++) {
                    Component m = target.getComponent(i);
                    if (!m.isVisible()) continue;

                    Dimension d = preferred ? m.getPreferredSize() : m.getMinimumSize();

                    if (rowWidth + d.width > maxWidth && rowWidth > 0) {
                        width     = Math.max(width, rowWidth);
                        height   += rowHeight + vgap;
                        rowWidth  = 0;
                        rowHeight = 0;
                    }
                    if (rowWidth != 0) rowWidth += hgap;
                    rowWidth  += d.width;
                    rowHeight  = Math.max(rowHeight, d.height);
                }

                width   = Math.max(width, rowWidth);
                height += rowHeight + insets.top + insets.bottom + vgap * 2;
                return new Dimension(width, height);
            }
        }
    }
}
