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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Snacks & Drinks add-on screen — shown after {@link SeatSelectionScreen}.
 * Displays text-only snack cards (no images) with per-item steppers and updates
 * the live order summary before proceeding to checkout.
 *
 * Requires FlatLaf (com.formdev:flatlaf) and Java 17+.
 */
public class SnacksScreen extends JFrame {

    // ---- Shared style: copy this block into every screen -------------------
    static final String ACCENT    = "#6366F1";   // indigo
    static final int    ARC       = 12;          // corner radius
    static final int    FIELD_PAD = 10;          // vertical padding in inputs

    public static void installTheme() {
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

    private static final String PESO  = "\u20B1";
    private static final String GREEN = "#4ADE80";
    private static final double STUDENT_DISCOUNT = 0.10;
    private static final double SENIOR_DISCOUNT  = 0.20;
    private static final int    MAX_PER_ITEM     = 10;

    private static final int THUMB_W = 64; // exact 2:3 aspect ratio
    private static final int THUMB_H = 96;

    private static final Color CARD_BG     = new Color(0x2D, 0x2F, 0x34);
    private static final Color ACCENT_COL  = Color.decode(ACCENT);

    private record SnackItem(String name, double price, String details) {}

    private static final List<SnackItem> SNACK_CATALOG = List.of(
            new SnackItem("Regular Popcorn",          90.00,  "Choose variant at any counter on screening day"),
            new SnackItem("Pop Pouch Popcorn",        135.00, "Choose variant at any counter on screening day"),
            new SnackItem("XL Bucket Popcorn",        175.00, "Choose variant at any counter on screening day"),
            new SnackItem("Regular Drinks",           70.00,  "Choose variant at any counter on screening day"),
            new SnackItem("Large Drinks",             80.00,  "Choose variant at any counter on screening day"),
            new SnackItem("SM Purified Drinking Water", 35.00, ""),
            new SnackItem("Classic Hotdog Sandwich",  95.00,  ""),
            new SnackItem("Hotdog Bites",             95.00,  ""),
            new SnackItem("Chicken Nuggets",          140.00, ""),
            new SnackItem("Popcorn Value Treat 2",    280.00, "1 XL Bucket Popcorn \u00B7 2 16oz Beverages"),
            new SnackItem("Combo 1",                  255.00, "1 Hotdog Sandwich \u00B7 1 Fries \u00B7 1 16oz Beverage"),
            new SnackItem("Popcorn Value Treat 1",    140.00, "1 Regular Popcorn \u00B7 1 Soda")
    );

    private final Account currentUser;
    private final Movie movie;
    private final int regularQty;
    private final int studentQty;
    private final int seniorQty;
    private final double discount;
    private final double ticketTotal;
    private final List<String> selectedSeats;

    private final Map<String, Integer> snackCounts = new LinkedHashMap<>();
    private final Map<String, SnackCardRefs> snackCards = new LinkedHashMap<>();

    private final JPanel breakdownPanel = new JPanel();
    private JPanel summaryCard;
    private final JLabel cardTotalValue = new JLabel();
    private final JLabel barTotalValue  = new JLabel();
    private final JButton skipBtn       = padded(new JButton("Skip"));
    private final JButton continueBtn   = new JButton("Continue \u2192");

    public SnacksScreen() {
        this(Database.getDefaultAccountByRole(Database.ROLE_USER),
                defaultPreviewMovie(), 2, 0, 0, 0.0,
                defaultPreviewTotal(2), List.of("A5", "A6"), Map.of());
    }

    public SnacksScreen(
            Account currentUser,
            Movie movie,
            int regularQty,
            int studentQty,
            int seniorQty,
            double discount,
            double ticketTotal,
            List<String> selectedSeats,
            Map<String, Integer> initialSnacks
    ) {
        super("Lumen Cinema \u2014 Snacks");
        this.currentUser   = currentUser;
        this.movie         = movie != null ? movie : defaultPreviewMovie();
        this.regularQty    = Math.max(0, regularQty);
        this.studentQty    = Math.max(0, studentQty);
        this.seniorQty     = Math.max(0, seniorQty);
        this.discount      = Math.max(0, discount);
        this.ticketTotal   = Math.max(0, ticketTotal);
        this.selectedSeats = selectedSeats != null ? List.copyOf(selectedSeats) : List.of();

        for (SnackItem item : SNACK_CATALOG) {
            int initQty = initialSnacks != null ? Math.max(0, Math.min(MAX_PER_ITEM, initialSnacks.getOrDefault(item.name(), 0))) : 0;
            snackCounts.put(item.name(), initQty);
        }

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setContentPane(buildRoot());
        setSize(1120, 700);
        setMinimumSize(new Dimension(880, 580));
        setLocationRelativeTo(null);
        refreshSummary();
    }

    // =========================================================================
    // Layout
    // =========================================================================

    private JPanel buildRoot() {
        var root = new JPanel(new BorderLayout());
        root.add(buildTopBar(), BorderLayout.NORTH);
        root.add(buildBody(),   BorderLayout.CENTER);
        root.add(buildFooter(), BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildTopBar() {
        var bar = new JPanel(new BorderLayout(16, 0));
        bar.setBorder(new EmptyBorder(16, 24, 16, 24));

        var brand = new JLabel("LUMEN CINEMA");
        brand.putClientProperty(FlatClientProperties.STYLE, "foreground: " + ACCENT + "; font: bold");

        var heading = title("Add snacks?");
        var sub = muted("Optional \u2014 pick food & drinks or skip straight to checkout");

        var left = new JPanel();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setOpaque(false);
        for (var c : new JComponent[]{ brand, heading, sub }) {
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
        var grid = new JPanel(new GridLayout(0, 3, 14, 14));
        grid.setOpaque(false);
        for (SnackItem item : SNACK_CATALOG) {
            SnackCardRefs refs = createSnackCard(item);
            snackCards.put(item.name(), refs);
            grid.add(refs.card());
        }

        var gridShell = new JPanel(new BorderLayout());
        gridShell.setOpaque(false);
        gridShell.add(grid, BorderLayout.NORTH);

        var scroll = new JScrollPane(gridShell);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

        var summaryWrap = new JPanel(new BorderLayout());
        summaryWrap.setOpaque(false);
        summaryWrap.add(buildSummaryCard(), BorderLayout.NORTH);

        var body = new JPanel(new BorderLayout(28, 0));
        body.setBorder(new EmptyBorder(20, 24, 20, 24));
        body.add(scroll,      BorderLayout.CENTER);
        body.add(summaryWrap, BorderLayout.EAST);
        return body;
    }

    private SnackCardRefs createSnackCard(SnackItem item) {
        var card = new JPanel(new BorderLayout(0, 10)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(CARD_BG);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), ARC, ARC));
                g2.dispose();
                super.paintComponent(g);
            }
        };
        card.setOpaque(false);
        card.setBorder(new FlatLineBorder(
                new Insets(14, 14, 14, 14),
                UIManager.getColor("Component.borderColor"), 1, ARC));

        // ---- Top text-only details (name + optional description) -----------
        var nameLbl = new JLabel("<html><body style='width: 185px'>" + escapeHtml(item.name()) + "</body></html>");
        nameLbl.putClientProperty(FlatClientProperties.STYLE, "font: bold +1");

        var topText = new JPanel();
        topText.setLayout(new BoxLayout(topText, BoxLayout.Y_AXIS));
        topText.setOpaque(false);
        nameLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        topText.add(nameLbl);

        if (item.details() != null && !item.details().isBlank()) {
            topText.add(Box.createVerticalStrut(4));
            var descLbl = new JLabel("<html><body style='width: 185px'>" + escapeHtml(item.details()) + "</body></html>");
            descLbl.putClientProperty(FlatClientProperties.STYLE,
                    "foreground: $Label.disabledForeground; font: -1");
            descLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
            topText.add(descLbl);
        }

        // ---- Bottom price & quantity stepper -------------------------------
        var priceLbl = new JLabel(String.format("%s%.2f", PESO, item.price()));
        priceLbl.putClientProperty(FlatClientProperties.STYLE, "foreground: " + ACCENT + "; font: bold +1");

        var minus    = stepperButton("\u2212");
        var qtyLabel = new JLabel("0", SwingConstants.CENTER);
        qtyLabel.putClientProperty(FlatClientProperties.STYLE, "font: bold +2");
        qtyLabel.setPreferredSize(new Dimension(24, 30));
        var plus     = stepperButton("+");

        minus.addActionListener(e -> adjustSnack(item.name(), -1));
        plus.addActionListener(e  -> adjustSnack(item.name(), +1));

        var stepper = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        stepper.setOpaque(false);
        stepper.add(minus);
        stepper.add(qtyLabel);
        stepper.add(plus);

        var bottomRow = new JPanel(new BorderLayout(8, 0));
        bottomRow.setOpaque(false);
        bottomRow.add(priceLbl, BorderLayout.WEST);
        bottomRow.add(stepper,  BorderLayout.EAST);

        card.add(topText,   BorderLayout.CENTER);
        card.add(bottomRow, BorderLayout.SOUTH);

        return new SnackCardRefs(card, minus, qtyLabel, plus);
    }

    private static JButton stepperButton(String symbol) {
        var b = new JButton(symbol);
        b.setPreferredSize(new Dimension(30, 30));
        b.setMargin(new Insets(0, 0, 0, 0));
        b.setFocusable(false);
        b.putClientProperty(FlatClientProperties.STYLE, "arc: 999; font: bold");
        return b;
    }

    private JPanel buildSummaryCard() {
        var card = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(CARD_BG);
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
        header.add(poster,    BorderLayout.WEST);
        header.add(movieMeta, BorderLayout.CENTER);
        header.setAlignmentX(Component.LEFT_ALIGNMENT);
        header.setMaximumSize(new Dimension(Integer.MAX_VALUE, header.getPreferredSize().height));

        card.add(header);
        card.add(Box.createVerticalStrut(14));
        card.add(alignedSeparator());
        card.add(Box.createVerticalStrut(12));

        // ---- Showtime & Seats metadata -------------------------------------
        String seatsText = selectedSeats.isEmpty() ? "\u2014" : String.join(", ", selectedSeats);
        card.add(metaRow("DATE", movie.showDate()));
        card.add(Box.createVerticalStrut(6));
        card.add(metaRow("TIME", movie.showTime()));
        card.add(Box.createVerticalStrut(6));
        card.add(metaRow("HALL", movie.hall()));
        card.add(Box.createVerticalStrut(6));
        card.add(metaRow("SEATS", seatsText));
        card.add(Box.createVerticalStrut(12));
        card.add(alignedSeparator());
        card.add(Box.createVerticalStrut(12));

        // ---- Live breakdown (Tickets + Snacks) -----------------------------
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
        totalRow.add(totalLbl,       BorderLayout.WEST);
        totalRow.add(cardTotalValue, BorderLayout.EAST);
        totalRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, totalRow.getPreferredSize().height));
        card.add(totalRow);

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

        skipBtn.addActionListener(e -> onSkip());

        continueBtn.putClientProperty(FlatClientProperties.STYLE,
                "background: " + ACCENT + "; foreground: #FFFFFF; font: bold; margin: "
                        + FIELD_PAD + ",20," + FIELD_PAD + ",20");
        continueBtn.addActionListener(e -> onContinue());
        getRootPane().setDefaultButton(continueBtn);

        var right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 14, 0));
        right.setOpaque(false);
        right.add(totalCap);
        right.add(barTotalValue);
        right.add(skipBtn);
        right.add(continueBtn);

        var bar = new JPanel(new BorderLayout());
        bar.setBorder(new EmptyBorder(14, 24, 16, 24));
        bar.add(left,  BorderLayout.WEST);
        bar.add(right, BorderLayout.EAST);

        var wrapper = new JPanel(new BorderLayout());
        wrapper.add(new JSeparator(), BorderLayout.NORTH);
        wrapper.add(bar, BorderLayout.CENTER);
        return wrapper;
    }

    // =========================================================================
    // State updates & calculations
    // =========================================================================

    private void adjustSnack(String name, int delta) {
        int current = snackCounts.getOrDefault(name, 0);
        int updated = Math.max(0, Math.min(MAX_PER_ITEM, current + delta));
        if (updated == current) return;
        snackCounts.put(name, updated);
        refreshSummary();
    }

    private void refreshSummary() {
        Color defaultBorder = UIManager.getColor("Component.borderColor");
        int totalSnackQty = 0;
        double snacksSubtotal = 0.0;

        for (SnackItem item : SNACK_CATALOG) {
            int qty = snackCounts.getOrDefault(item.name(), 0);
            totalSnackQty += qty;
            snacksSubtotal += qty * item.price();

            SnackCardRefs refs = snackCards.get(item.name());
            if (refs != null) {
                refs.qtyLabel().setText(String.valueOf(qty));
                refs.minus().setEnabled(qty > 0);
                refs.plus().setEnabled(qty < MAX_PER_ITEM);
                refs.card().setBorder(new FlatLineBorder(
                        new Insets(14, 14, 14, 14),
                        qty > 0 ? ACCENT_COL : defaultBorder,
                        qty > 0 ? 1.5f : 1f,
                        ARC));
            }
        }

        double basePrice   = Math.max(0, movie.price());
        double studentUnit = roundCents(basePrice * (1.0 - STUDENT_DISCOUNT));
        double seniorUnit  = roundCents(basePrice * (1.0 - SENIOR_DISCOUNT));

        breakdownPanel.removeAll();
        if (regularQty > 0) addBreakdownRow(regularQty + " \u00D7 Regular",      regularQty * basePrice,   false);
        if (studentQty > 0) addBreakdownRow(studentQty + " \u00D7 Student",      studentQty * studentUnit, false);
        if (seniorQty > 0)  addBreakdownRow(seniorQty  + " \u00D7 Senior / PWD", seniorQty  * seniorUnit,  false);
        if (discount > 0)   addBreakdownRow("Discounts saved", -discount, true);

        if (totalSnackQty > 0) {
            breakdownPanel.add(Box.createVerticalStrut(4));
            for (SnackItem item : SNACK_CATALOG) {
                int qty = snackCounts.getOrDefault(item.name(), 0);
                if (qty > 0) {
                    addBreakdownRow(qty + " \u00D7 " + item.name(), qty * item.price(), false);
                }
            }
        } else {
            var noSnacks = muted("No snacks added");
            noSnacks.setAlignmentX(Component.LEFT_ALIGNMENT);
            breakdownPanel.add(Box.createVerticalStrut(2));
            breakdownPanel.add(noSnacks);
        }

        breakdownPanel.revalidate();
        breakdownPanel.repaint();
        if (summaryCard != null) {
            summaryCard.revalidate();
            summaryCard.repaint();
        }

        double grandTotal = ticketTotal + snacksSubtotal;
        String formatted = String.format("%s%.2f", PESO, grandTotal);
        cardTotalValue.setText(formatted);
        barTotalValue.setText(formatted);
        continueBtn.setEnabled(true);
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

        var row = new JPanel(new BorderLayout(8, 0));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.add(left,  BorderLayout.CENTER);
        row.add(right, BorderLayout.EAST);
        breakdownPanel.add(row);
        breakdownPanel.add(Box.createVerticalStrut(4));
    }

    private double computeSnacksTotal() {
        double sum = 0.0;
        for (SnackItem item : SNACK_CATALOG) {
            sum += snackCounts.getOrDefault(item.name(), 0) * item.price();
        }
        return roundCents(sum);
    }

    private String formattedSnacksSummary() {
        List<String> parts = new ArrayList<>();
        for (SnackItem item : SNACK_CATALOG) {
            int qty = snackCounts.getOrDefault(item.name(), 0);
            if (qty > 0) parts.add(qty + "x " + item.name());
        }
        return String.join(", ", parts);
    }

    // =========================================================================
    // Navigation Actions
    // =========================================================================

    private void onBack() {
        new SeatSelectionScreen(currentUser, movie, regularQty, studentQty, seniorQty,
                discount, ticketTotal, selectedSeats).setVisible(true);
        dispose();
    }

    private void onSkip() {
        for (SnackItem item : SNACK_CATALOG) {
            snackCounts.put(item.name(), 0);
        }
        refreshSummary();
        proceedToCheckout("", 0.0);
    }

    private void onContinue() {
        proceedToCheckout(formattedSnacksSummary(), computeSnacksTotal());
    }

    private void proceedToCheckout(String snacksText, double snacksTotal) {
        double grandTotal = ticketTotal + snacksTotal;

        // TODO: Open Checkout / Payment screen with currentUser, movie, ticket counts, selectedSeats, snacksText, discount, ticketTotal, snacksTotal, grandTotal
        var msg = new StringBuilder();
        msg.append(movie.title()).append(" (").append(movie.format()).append(")\n");
        msg.append(movie.showDate()).append(" at ").append(movie.showTime())
           .append(" \u00B7 ").append(movie.hall()).append("\n");
        msg.append("Seats: ").append(selectedSeats.isEmpty() ? "\u2014" : String.join(", ", selectedSeats)).append("\n");
        msg.append("Snacks: ").append(snacksText.isEmpty() ? "None" : snacksText).append("\n\n");
        msg.append(String.format("Total: %s%.2f%n%n(Payment / Checkout screen coming next.)", PESO, grandTotal));

        JOptionPane.showMessageDialog(this, msg.toString(), "Order Summary",
                JOptionPane.INFORMATION_MESSAGE);
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static JPanel metaRow(String key, String value) {
        var k = muted(key);
        k.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: bold -1");
        var v = new JLabel(value == null || value.isBlank() ? "\u2014" : value);
        v.putClientProperty(FlatClientProperties.STYLE, "font: bold");

        var r = new JPanel(new BorderLayout(10, 0));
        r.setOpaque(false);
        r.setAlignmentX(Component.LEFT_ALIGNMENT);
        r.add(k, BorderLayout.WEST);
        v.setHorizontalAlignment(SwingConstants.RIGHT);
        r.add(v, BorderLayout.CENTER);
        return r;
    }

    private static JSeparator alignedSeparator() {
        var sep = new JSeparator();
        sep.setAlignmentX(Component.LEFT_ALIGNMENT);
        sep.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        return sep;
    }

    private static double roundCents(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static ImageIcon loadPosterIcon(String posterPath, int targetW, int targetH) {
        if (posterPath == null || posterPath.isBlank()) return null;
        File direct = new File(posterPath);
        File file = direct.isFile()
                ? direct
                : new File("src" + File.separator + "assets" + File.separator + "posters", direct.getName());
        if (!file.isFile()) return null;

        try {
            BufferedImage src = ImageIO.read(file);
            if (src == null) return null;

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
            if (!m.comingSoon()) return m;
        }
        return new Movie(0, "Sample Movie", "", "src/assets/posters/poster1.png",
                "Regular", "Cinema 1", "2026-12-06", "14:30", 300.00, false, 0);
    }

    private static double defaultPreviewTotal(int qty) {
        return Math.max(0, defaultPreviewMovie().price()) * qty;
    }

    private record SnackCardRefs(JPanel card, JButton minus, JLabel qtyLabel, JButton plus) {}

    public static void main(String[] args) {
        Database.init();
        installTheme();
        SwingUtilities.invokeLater(() -> new SnacksScreen().setVisible(true));
    }
}
