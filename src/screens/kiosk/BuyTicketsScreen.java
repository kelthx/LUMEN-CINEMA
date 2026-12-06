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

/**
 * Buy Tickets screen — shown after selecting a movie on
 * {@link MovieSelectionScreen}.
 * Lets the customer pick quantities for Regular, Student (10% off), and
 * Senior/PWD (20% off)
 * tickets with a live order summary before proceeding to seat selection.
 *
 * Requires FlatLaf (com.formdev:flatlaf) and Java 17+.
 */
public class BuyTicketsScreen extends JFrame {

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
    private static final String GREEN = "#4ADE80";
    private static final int MAX_TICKETS = 8;

    private static final double STUDENT_DISCOUNT = 0.10;
    private static final double SENIOR_DISCOUNT = 0.20;

    private static final int THUMB_W = 64; // exact 2:3 aspect ratio
    private static final int THUMB_H = 96;

    private final Account currentUser;
    private final Movie movie;

    private int regularQty = 1;
    private int studentQty = 0;
    private int seniorQty = 0;

    private TicketRowRefs regularRow;
    private TicketRowRefs studentRow;
    private TicketRowRefs seniorRow;

    private final JPanel breakdownPanel = new JPanel();
    private JPanel summaryCard;
    private final JLabel cardTotalValue = new JLabel();
    private final JLabel barTotalValue = new JLabel();
    private final JButton chooseSeats = new JButton("Choose Seats \u2192");

    public BuyTicketsScreen() {
        this(Database.getDefaultAccountByRole(Database.ROLE_USER), defaultPreviewMovie());
    }

    public BuyTicketsScreen(Account currentUser, Movie movie) {
        this(currentUser, movie, 1, 0, 0);
    }

    public BuyTicketsScreen(Account currentUser, Movie movie, int regularQty, int studentQty, int seniorQty) {
        super("Lumen Cinema \u2014 Buy Tickets");
        this.currentUser = currentUser;
        this.movie = movie != null ? movie : defaultPreviewMovie();
        this.regularQty = Math.max(0, regularQty);
        this.studentQty = Math.max(0, studentQty);
        this.seniorQty = Math.max(0, seniorQty);

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setContentPane(buildRoot());
        setSize(960, 640);
        setMinimumSize(new Dimension(780, 540));
        setLocationRelativeTo(null);
        refreshSummary();
    }

    // =========================================================================
    // Layout
    // =========================================================================

    private JPanel buildRoot() {
        var root = new JPanel(new BorderLayout());
        root.add(buildTopBar(), BorderLayout.NORTH);
        root.add(buildBody(), BorderLayout.CENTER);
        root.add(buildFooter(), BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildTopBar() {
        var bar = new JPanel(new BorderLayout(16, 0));
        bar.setBorder(new EmptyBorder(16, 24, 16, 24));

        var brand = new JLabel("LUMEN CINEMA");
        brand.putClientProperty(FlatClientProperties.STYLE, "foreground: " + ACCENT + "; font: bold");

        var heading = title("How many tickets?");
        var sub = muted("Up to " + MAX_TICKETS + " tickets per order");

        var left = new JPanel();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setOpaque(false);
        for (var c : new JComponent[] { brand, heading, sub }) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            left.add(c);
            left.add(Box.createVerticalStrut(2));
        }

        bar.add(left, BorderLayout.WEST);

        var wrapper = new JPanel(new BorderLayout());
        wrapper.add(bar, BorderLayout.CENTER);
        wrapper.add(new JSeparator(), BorderLayout.SOUTH);
        return wrapper;
    }

    private JPanel buildBody() {
        double basePrice = Math.max(0, movie.price());
        double studentPrice = roundCents(basePrice * (1.0 - STUDENT_DISCOUNT));
        double seniorPrice = roundCents(basePrice * (1.0 - SENIOR_DISCOUNT));

        regularRow = createTicketRow(
                "Regular",
                "Standard cinema admission",
                basePrice,
                () -> regularQty,
                val -> regularQty = val);
        studentRow = createTicketRow(
                "Student (10% Off)",
                "Show valid student ID at the entrance",
                studentPrice,
                () -> studentQty,
                val -> studentQty = val);
        seniorRow = createTicketRow(
                "Senior / PWD (20% Off)",
                "Show valid Senior Citizen or PWD ID at the entrance",
                seniorPrice,
                () -> seniorQty,
                val -> seniorQty = val);

        var list = new JPanel();
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setOpaque(false);
        list.add(regularRow.panel());
        list.add(new JSeparator());
        list.add(studentRow.panel());
        list.add(new JSeparator());
        list.add(seniorRow.panel());
        list.add(new JSeparator());
        list.add(Box.createVerticalGlue());

        var leftWrapper = new JPanel(new BorderLayout());
        leftWrapper.setOpaque(false);
        leftWrapper.add(list, BorderLayout.NORTH);

        var summaryWrap = new JPanel(new BorderLayout());
        summaryWrap.setOpaque(false);
        summaryWrap.add(buildSummaryCard(), BorderLayout.NORTH);

        var body = new JPanel(new BorderLayout(36, 0));
        body.setBorder(new EmptyBorder(24, 24, 24, 24));
        body.add(leftWrapper, BorderLayout.CENTER);
        body.add(summaryWrap, BorderLayout.EAST);
        return body;
    }

    private TicketRowRefs createTicketRow(
            String name,
            String subtitle,
            double unitPrice,
            java.util.function.IntSupplier getter,
            java.util.function.IntConsumer setter) {
        var nameLabel = new JLabel(name);
        nameLabel.putClientProperty(FlatClientProperties.STYLE, "font: bold +2");
        var subLabel = muted(subtitle);

        var info = new JPanel();
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        info.setOpaque(false);
        nameLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        subLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        info.add(nameLabel);
        info.add(Box.createVerticalStrut(4));
        info.add(subLabel);

        var priceLabel = new JLabel(String.format("%s%.2f", PESO, unitPrice));
        priceLabel.putClientProperty(FlatClientProperties.STYLE, "font: bold +1");
        priceLabel.setHorizontalAlignment(SwingConstants.RIGHT);

        var minus = stepperButton("\u2212");
        var qtyLabel = new JLabel("0", SwingConstants.CENTER);
        qtyLabel.putClientProperty(FlatClientProperties.STYLE, "font: bold +4");
        qtyLabel.setPreferredSize(new Dimension(34, 36));
        var plus = stepperButton("+");

        minus.addActionListener(e -> {
            int cur = getter.getAsInt();
            if (cur > 0) {
                setter.accept(cur - 1);
                refreshSummary();
            }
        });
        plus.addActionListener(e -> {
            if (totalTickets() < MAX_TICKETS) {
                setter.accept(getter.getAsInt() + 1);
                refreshSummary();
            }
        });

        var controls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        controls.setOpaque(false);
        controls.add(priceLabel);
        controls.add(Box.createHorizontalStrut(12));
        controls.add(minus);
        controls.add(qtyLabel);
        controls.add(plus);

        var row = new JPanel(new BorderLayout(16, 0));
        row.setOpaque(false);
        row.setBorder(new EmptyBorder(18, 0, 18, 0));
        row.add(info, BorderLayout.CENTER);
        row.add(controls, BorderLayout.EAST);

        return new TicketRowRefs(row, minus, qtyLabel, plus);
    }

    private static JButton stepperButton(String symbol) {
        var b = new JButton(symbol);
        b.setPreferredSize(new Dimension(38, 38));
        b.setFocusable(false);
        b.putClientProperty(FlatClientProperties.STYLE, "arc: 999; font: bold +2");
        return b;
    }

    private JPanel buildSummaryCard() {
        var card = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(0x2D, 0x2F, 0x34));
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), ARC, ARC));
                g2.dispose();
                super.paintComponent(g);
            }

            @Override
            public Dimension getPreferredSize() {
                Dimension d = super.getPreferredSize();
                return new Dimension(310, d.height);
            }
        };
        card.setOpaque(false);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new FlatLineBorder(
                new Insets(18, 18, 18, 18),
                UIManager.getColor("Component.borderColor"), 1, ARC));
        this.summaryCard = card;

        // ---- Movie header with 2:3 poster thumbnail ------------------------
        var poster = new JLabel();
        poster.setPreferredSize(new Dimension(THUMB_W, THUMB_H));
        poster.setMinimumSize(new Dimension(THUMB_W, THUMB_H));
        poster.setMaximumSize(new Dimension(THUMB_W, THUMB_H));
        poster.setHorizontalAlignment(SwingConstants.CENTER);
        ImageIcon icon = loadPosterIcon(movie.posterPath(), THUMB_W, THUMB_H);
        if (icon != null) {
            poster.setIcon(icon);
        } else {
            poster.setOpaque(true);
            poster.setText("2:3");
            poster.putClientProperty(FlatClientProperties.STYLE,
                    "background: #2D2D3A; foreground: $Label.disabledForeground; arc: " + ARC);
        }

        var movieTitle = new JLabel("<html><body style='width: 170px'>" + escapeHtml(movie.title()) + "</body></html>");
        movieTitle.putClientProperty(FlatClientProperties.STYLE, "font: bold +2");
        movieTitle.setToolTipText(movie.title());

        var formatBadge = new JLabel(movie.format());
        formatBadge.putClientProperty(FlatClientProperties.STYLE,
                "foreground: " + ACCENT + "; font: bold -1");

        var movieMeta = new JPanel();
        movieMeta.setLayout(new BoxLayout(movieMeta, BoxLayout.Y_AXIS));
        movieMeta.setOpaque(false);
        movieTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        formatBadge.setAlignmentX(Component.LEFT_ALIGNMENT);
        movieMeta.add(movieTitle);
        movieMeta.add(Box.createVerticalStrut(4));
        movieMeta.add(formatBadge);

        var header = new JPanel(new BorderLayout(12, 0));
        header.setOpaque(false);
        header.add(poster, BorderLayout.WEST);
        header.add(movieMeta, BorderLayout.CENTER);
        header.setAlignmentX(Component.LEFT_ALIGNMENT);
        header.setMaximumSize(new Dimension(Integer.MAX_VALUE, header.getPreferredSize().height));

        card.add(header);
        card.add(Box.createVerticalStrut(14));
        card.add(alignedSeparator());
        card.add(Box.createVerticalStrut(12));

        // ---- Showtime metadata ---------------------------------------------
        card.add(metaRow("DATE", movie.showDate()));
        card.add(Box.createVerticalStrut(6));
        card.add(metaRow("TIME", movie.showTime()));
        card.add(Box.createVerticalStrut(6));
        card.add(metaRow("HALL", movie.hall()));
        card.add(Box.createVerticalStrut(12));
        card.add(alignedSeparator());
        card.add(Box.createVerticalStrut(12));

        // ---- Live ticket breakdown -----------------------------------------
        breakdownPanel.setLayout(new BoxLayout(breakdownPanel, BoxLayout.Y_AXIS));
        breakdownPanel.setOpaque(false);
        breakdownPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(breakdownPanel);
        card.add(Box.createVerticalStrut(12));
        card.add(alignedSeparator());
        card.add(Box.createVerticalStrut(12));

        // ---- Card Total ----------------------------------------------------
        var totalLbl = muted("TOTAL");
        totalLbl.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: bold -1");
        cardTotalValue.putClientProperty(FlatClientProperties.STYLE,
                "foreground: " + ACCENT + "; font: bold +8");

        var totalRow = new JPanel(new BorderLayout());
        totalRow.setOpaque(false);
        totalRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        totalRow.add(totalLbl, BorderLayout.WEST);
        totalRow.add(cardTotalValue, BorderLayout.EAST);
        totalRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, totalRow.getPreferredSize().height));
        card.add(totalRow);

        // Wrap in BorderLayout so preferred height fits content naturally
        var shell = new JPanel(new BorderLayout());
        shell.setOpaque(false);
        shell.add(card, BorderLayout.NORTH);
        return shell;
    }

    private JPanel buildFooter() {
        var back = padded(new JButton("\u2190 Back"));
        back.addActionListener(e -> onBack());

        var left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.setOpaque(false);
        left.add(back);

        var totalCap = muted("TOTAL");
        totalCap.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: bold -1");
        barTotalValue.putClientProperty(FlatClientProperties.STYLE, "font: bold +8");

        chooseSeats.putClientProperty(FlatClientProperties.STYLE,
                "background: " + ACCENT + "; foreground: #FFFFFF; font: bold; margin: "
                        + FIELD_PAD + ",20," + FIELD_PAD + ",20");
        chooseSeats.addActionListener(e -> onChooseSeats());
        getRootPane().setDefaultButton(chooseSeats);

        var right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 14, 0));
        right.setOpaque(false);
        right.add(totalCap);
        right.add(barTotalValue);
        right.add(chooseSeats);

        var bar = new JPanel(new BorderLayout());
        bar.setBorder(new EmptyBorder(14, 24, 16, 24));
        bar.add(left, BorderLayout.WEST);
        bar.add(right, BorderLayout.EAST);

        var wrapper = new JPanel(new BorderLayout());
        wrapper.add(new JSeparator(), BorderLayout.NORTH);
        wrapper.add(bar, BorderLayout.CENTER);
        return wrapper;
    }

    // =========================================================================
    // State updates & calculations
    // =========================================================================

    private void refreshSummary() {
        int totalQty = totalTickets();
        boolean canAdd = totalQty < MAX_TICKETS;

        updateRowState(regularRow, regularQty, canAdd);
        updateRowState(studentRow, studentQty, canAdd);
        updateRowState(seniorRow, seniorQty, canAdd);

        double basePrice = Math.max(0, movie.price());
        double studentUnit = roundCents(basePrice * (1.0 - STUDENT_DISCOUNT));
        double seniorUnit = roundCents(basePrice * (1.0 - SENIOR_DISCOUNT));

        double regularSub = regularQty * basePrice;
        double studentSub = studentQty * studentUnit;
        double seniorSub = seniorQty * seniorUnit;
        double discountTotal = (studentQty * (basePrice - studentUnit))
                + (seniorQty * (basePrice - seniorUnit));
        double grandTotal = regularSub + studentSub + seniorSub;

        breakdownPanel.removeAll();
        if (totalQty == 0) {
            var empty = muted("No tickets selected");
            empty.setAlignmentX(Component.LEFT_ALIGNMENT);
            breakdownPanel.add(empty);
        } else {
            if (regularQty > 0)
                addBreakdownRow(regularQty + " \u00D7 Regular", regularSub, false);
            if (studentQty > 0)
                addBreakdownRow(studentQty + " \u00D7 Student", studentSub, false);
            if (seniorQty > 0)
                addBreakdownRow(seniorQty + " \u00D7 Senior / PWD", seniorSub, false);
            if (discountTotal > 0) {
                breakdownPanel.add(Box.createVerticalStrut(4));
                addBreakdownRow("Discounts saved", -discountTotal, true);
            }
        }
        breakdownPanel.revalidate();
        breakdownPanel.repaint();
        if (summaryCard != null) {
            summaryCard.revalidate();
            summaryCard.repaint();
        }

        String formattedTotal = String.format("%s%.2f", PESO, grandTotal);
        cardTotalValue.setText(formattedTotal);
        barTotalValue.setText(formattedTotal);
        chooseSeats.setEnabled(totalQty > 0);
    }

    private void updateRowState(TicketRowRefs refs, int qty, boolean canAdd) {
        refs.qtyLabel().setText(String.valueOf(qty));
        refs.minus().setEnabled(qty > 0);
        refs.plus().setEnabled(canAdd);
    }

    private void addBreakdownRow(String label, double amount, boolean isDiscount) {
        var left = isDiscount ? new JLabel(label) : muted(label);
        String amountText = isDiscount
                ? String.format("-%s%.2f", PESO, Math.abs(amount))
                : String.format("%s%.2f", PESO, amount);
        var right = new JLabel(amountText);
        if (isDiscount) {
            left.putClientProperty(FlatClientProperties.STYLE, "foreground: " + GREEN);
            right.putClientProperty(FlatClientProperties.STYLE, "foreground: " + GREEN + "; font: bold");
        }

        var row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.add(left, BorderLayout.WEST);
        row.add(right, BorderLayout.EAST);
        breakdownPanel.add(row);
        breakdownPanel.add(Box.createVerticalStrut(4));
    }

    private int totalTickets() {
        return regularQty + studentQty + seniorQty;
    }

    private static double roundCents(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    // =========================================================================
    // Actions
    // =========================================================================

    private void onBack() {
        new MovieSelectionScreen(currentUser).setVisible(true);
        dispose();
    }

    private void onChooseSeats() {
        double basePrice = Math.max(0, movie.price());
        double studentUnit = roundCents(basePrice * (1.0 - STUDENT_DISCOUNT));
        double seniorUnit = roundCents(basePrice * (1.0 - SENIOR_DISCOUNT));
        double total = regularQty * basePrice + studentQty * studentUnit + seniorQty * seniorUnit;
        double discount = studentQty * (basePrice - studentUnit) + seniorQty * (basePrice - seniorUnit);

        new SeatSelectionScreen(currentUser, movie, regularQty, studentQty, seniorQty, discount, total)
                .setVisible(true);
        dispose();
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private static String escapeHtml(String s) {
        if (s == null)
            return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static JPanel metaRow(String key, String value) {
        var k = muted(key);
        k.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: bold -1");
        var v = new JLabel(value == null || value.isBlank() ? "\u2014" : value);
        v.putClientProperty(FlatClientProperties.STYLE, "font: bold");

        var r = new JPanel(new BorderLayout());
        r.setOpaque(false);
        r.setAlignmentX(Component.LEFT_ALIGNMENT);
        r.add(k, BorderLayout.WEST);
        r.add(v, BorderLayout.EAST);
        return r;
    }

    private static JSeparator alignedSeparator() {
        var sep = new JSeparator();
        sep.setAlignmentX(Component.LEFT_ALIGNMENT);
        sep.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        return sep;
    }

    private static ImageIcon loadPosterIcon(String posterPath, int targetW, int targetH) {
        if (posterPath == null || posterPath.isBlank())
            return null;
        File direct = new File(posterPath);
        File file = direct.isFile()
                ? direct
                : new File("src" + File.separator + "assets" + File.separator + "posters", direct.getName());
        if (!file.isFile())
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

    private static Movie defaultPreviewMovie() {
        List<Movie> movies = Database.getAllMovies();
        for (Movie m : movies) {
            if (!m.comingSoon())
                return m;
        }
        return new Movie(0, "Sample Movie", "", "src/assets/posters/poster1.png",
                "Regular", "Cinema 1", "2026-12-06", "14:30", 300.00, false, 0);
    }

    private record TicketRowRefs(JPanel panel, JButton minus, JLabel qtyLabel, JButton plus) {
    }

    public static void main(String[] args) {
        Database.init();
        installTheme();
        SwingUtilities.invokeLater(() -> new BuyTicketsScreen().setVisible(true));
    }
}
