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
import java.awt.geom.QuadCurve2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Seat Selection screen — shown after {@link BuyTicketsScreen}.
 * Renders the hall's seat map, marks seats reserved in {@code cinema.db} as taken,
 * and lets the customer pick the exact number of seats matching their ticket count.
 *
 * Requires FlatLaf (com.formdev:flatlaf) and Java 17+.
 */
public class SeatSelectionScreen extends JFrame {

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

    private static final int THUMB_W = 64; // exact 2:3 aspect ratio
    private static final int THUMB_H = 96;

    private static final Color COLOR_ACCENT       = Color.decode(ACCENT);
    private static final Color COLOR_ACCENT_LIGHT = new Color(0x81, 0x8C, 0xF8);
    private static final Color COLOR_FREE_BG      = new Color(0x28, 0x28, 0x38);
    private static final Color COLOR_FREE_HOVER   = new Color(0x34, 0x34, 0x4A);
    private static final Color COLOR_FREE_BORDER  = new Color(0x3D, 0x3D, 0x52);
    private static final Color COLOR_TAKEN_BG       = new Color(0x18, 0x18, 0x22);
    private static final Color COLOR_TAKEN_BORDER   = new Color(0x25, 0x25, 0x33);
    private static final Color COLOR_TAKEN_SLASH    = new Color(0x3E, 0x3E, 0x52);
    private static final Color COLOR_BLOCKED_BG     = new Color(0x5B, 0x18, 0x1C);
    private static final Color COLOR_BLOCKED_BORDER = new Color(0xEF, 0x44, 0x44);
    private static final Color COLOR_BLOCKED_MARK   = new Color(0xF8, 0x71, 0x71);

    private final Account currentUser;
    private final Movie movie;
    private final int regularQty;
    private final int studentQty;
    private final int seniorQty;
    private final double discount;
    private final double total;
    private final int requiredSeats;

    private final int rowCount;
    private final int colsPerRow;
    private final int aisleAfterCol;
    private final Set<String> takenSeats;
    private final Set<String> blockedSeats;
    private final Map<String, SeatButton> seatButtons = new LinkedHashMap<>();
    private final List<String> selectedSeats = new ArrayList<>();

    private final JLabel selectionSubtitle = muted("");
    private final JLabel seatsSummaryValue = new JLabel("\u2014");
    private final JButton continueBtn      = new JButton("Continue \u2192");

    public SeatSelectionScreen() {
        this(Database.getDefaultAccountByRole(Database.ROLE_USER),
                defaultPreviewMovie(), 2, 0, 0, 0.0, defaultPreviewTotal(2));
    }

    public SeatSelectionScreen(
            Account currentUser,
            Movie movie,
            int regularQty,
            int studentQty,
            int seniorQty,
            double discount,
            double total
    ) {
        this(currentUser, movie, regularQty, studentQty, seniorQty, discount, total, List.of());
    }

    public SeatSelectionScreen(
            Account currentUser,
            Movie movie,
            int regularQty,
            int studentQty,
            int seniorQty,
            double discount,
            double total,
            List<String> initialSelectedSeats
    ) {
        super("Lumen Cinema \u2014 Seat Selection");
        this.currentUser   = currentUser;
        this.movie         = movie != null ? movie : defaultPreviewMovie();
        this.regularQty    = Math.max(0, regularQty);
        this.studentQty    = Math.max(0, studentQty);
        this.seniorQty     = Math.max(0, seniorQty);
        this.discount      = Math.max(0, discount);
        this.total         = Math.max(0, total);
        this.requiredSeats = Math.max(1, this.regularQty + this.studentQty + this.seniorQty);

        boolean directorsClub = "Director's Club".equalsIgnoreCase(this.movie.format());
        this.rowCount      = directorsClub ? 5 : 8;   // A-E for Director's Club, A-H otherwise
        this.colsPerRow    = directorsClub ? 8 : 14;  // 8 wide VIP vs 14 standard seats/row
        this.aisleAfterCol = colsPerRow / 2;
        this.takenSeats    = Database.getTakenSeats(this.movie.id());
        this.blockedSeats  = this.movie.id() > 0
                ? Database.getBlockedSeats(this.movie.id())
                : Database.parseSeatCodes(this.movie.blockedSeats());

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setContentPane(buildRoot());
        if (initialSelectedSeats != null) {
            for (String code : initialSelectedSeats) {
                if (seatButtons.containsKey(code) && !takenSeats.contains(code)
                        && !blockedSeats.contains(code)
                        && !selectedSeats.contains(code) && selectedSeats.size() < requiredSeats) {
                    selectedSeats.add(code);
                }
            }
        }
        setSize(1120, 700);
        setMinimumSize(new Dimension(880, 580));
        setLocationRelativeTo(null);
        refreshSelectionState(null);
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

        var heading = title("Pick " + requiredSeats + (requiredSeats == 1 ? " Seat" : " Seats"));

        var left = new JPanel();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setOpaque(false);
        for (var c : new JComponent[]{ brand, heading, selectionSubtitle }) {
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
        var stage = buildSeatStage();

        var summaryWrap = new JPanel(new BorderLayout());
        summaryWrap.setOpaque(false);
        summaryWrap.add(buildSummaryCard(), BorderLayout.NORTH);

        var body = new JPanel(new BorderLayout(32, 0));
        body.setBorder(new EmptyBorder(20, 24, 20, 24));
        body.add(stage,       BorderLayout.CENTER);
        body.add(summaryWrap, BorderLayout.EAST);
        return body;
    }

    private JPanel buildSeatStage() {
        var stage = new JPanel();
        stage.setLayout(new BoxLayout(stage, BoxLayout.Y_AXIS));
        stage.setOpaque(false);

        var screenBanner = new ScreenArcBanner();
        screenBanner.setAlignmentX(Component.CENTER_ALIGNMENT);

        var gridPanel = buildSeatGrid();
        gridPanel.setAlignmentX(Component.CENTER_ALIGNMENT);

        var legend = buildLegend();
        legend.setAlignmentX(Component.CENTER_ALIGNMENT);

        stage.add(Box.createVerticalGlue());
        stage.add(screenBanner);
        stage.add(Box.createVerticalStrut(20));
        stage.add(gridPanel);
        stage.add(Box.createVerticalStrut(20));
        stage.add(legend);
        stage.add(Box.createVerticalGlue());

        var scroll = new JScrollPane(stage);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.getHorizontalScrollBar().setUnitIncrement(16);

        var wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.add(scroll, BorderLayout.CENTER);
        return wrap;
    }

    private JPanel buildSeatGrid() {
        boolean spacious = colsPerRow <= 8;
        int seatW = spacious ? 46 : 36;
        int seatH = spacious ? 40 : 34;
        int gapX  = spacious ? 10 : 7;
        int gapY  = spacious ? 10 : 7;
        int aisleW = spacious ? 28 : 22;

        var rowsPanel = new JPanel();
        rowsPanel.setLayout(new BoxLayout(rowsPanel, BoxLayout.Y_AXIS));
        rowsPanel.setOpaque(false);

        for (int r = 0; r < rowCount; r++) {
            char rowLetter = (char) ('A' + r);

            var rowPanel = new JPanel();
            rowPanel.setLayout(new BoxLayout(rowPanel, BoxLayout.X_AXIS));
            rowPanel.setOpaque(false);
            rowPanel.setAlignmentX(Component.CENTER_ALIGNMENT);

            rowPanel.add(rowLabel(rowLetter));
            rowPanel.add(Box.createHorizontalStrut(14));

            for (int c = 1; c <= colsPerRow; c++) {
                String code = rowLetter + String.valueOf(c);
                boolean taken = takenSeats.contains(code);
                boolean blocked = !taken && blockedSeats.contains(code);
                SeatState initialState = taken ? SeatState.TAKEN
                        : (blocked ? SeatState.BLOCKED : SeatState.AVAILABLE);

                var btn = new SeatButton(code, String.valueOf(c), initialState, seatW, seatH);
                if (initialState == SeatState.AVAILABLE) {
                    btn.addActionListener(e -> onSeatClicked(code));
                }
                seatButtons.put(code, btn);
                rowPanel.add(btn);

                if (c == aisleAfterCol) {
                    rowPanel.add(Box.createHorizontalStrut(aisleW));
                } else if (c < colsPerRow) {
                    rowPanel.add(Box.createHorizontalStrut(gapX));
                }
            }

            rowPanel.add(Box.createHorizontalStrut(14));
            rowPanel.add(rowLabel(rowLetter));

            rowsPanel.add(rowPanel);
            if (r < rowCount - 1) {
                rowsPanel.add(Box.createVerticalStrut(gapY));
            }
        }
        return rowsPanel;
    }

    private static JLabel rowLabel(char letter) {
        var lbl = muted(String.valueOf(letter));
        lbl.setHorizontalAlignment(SwingConstants.CENTER);
        var dim = new Dimension(20, 24);
        lbl.setPreferredSize(dim);
        lbl.setMinimumSize(dim);
        lbl.setMaximumSize(dim);
        lbl.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: bold -1");
        return lbl;
    }

    private JPanel buildLegend() {
        var legend = new JPanel(new FlowLayout(FlowLayout.CENTER, 22, 0));
        legend.setOpaque(false);
        legend.add(legendItem(SeatLegendKind.AVAILABLE, "Available"));
        legend.add(legendItem(SeatLegendKind.SELECTED,  "Selected"));
        legend.add(legendItem(SeatLegendKind.TAKEN,     "Taken"));
        legend.add(legendItem(SeatLegendKind.BLOCKED,   "Blocked"));
        legend.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        return legend;
    }

    private static JPanel legendItem(SeatLegendKind kind, String text) {
        var swatch = new JComponent() {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(14, 14);
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();
                switch (kind) {
                    case AVAILABLE -> {
                        g2.setColor(COLOR_FREE_BG);
                        g2.fillRoundRect(0, 0, w, h, 5, 5);
                        g2.setColor(COLOR_FREE_BORDER);
                        g2.drawRoundRect(0, 0, w - 1, h - 1, 5, 5);
                    }
                    case SELECTED -> {
                        g2.setColor(COLOR_ACCENT);
                        g2.fillRoundRect(0, 0, w, h, 5, 5);
                    }
                    case TAKEN -> {
                        g2.setColor(COLOR_TAKEN_BG);
                        g2.fillRoundRect(0, 0, w, h, 5, 5);
                        g2.setColor(COLOR_TAKEN_BORDER);
                        g2.drawRoundRect(0, 0, w - 1, h - 1, 5, 5);
                        g2.setColor(COLOR_TAKEN_SLASH);
                        g2.drawLine(3, 3, w - 4, h - 4);
                    }
                    case BLOCKED -> {
                        g2.setColor(COLOR_BLOCKED_BORDER);
                        g2.fillRoundRect(0, 0, w, h, 5, 5);
                    }
                }
                g2.dispose();
            }
        };

        var label = muted(text);
        label.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground; font: -1");

        var p = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0));
        p.setOpaque(false);
        p.add(swatch);
        p.add(label);
        return p;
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
        card.add(metaRow("DATE", movie.showDate()));
        card.add(Box.createVerticalStrut(6));
        card.add(metaRow("TIME", movie.showTime()));
        card.add(Box.createVerticalStrut(6));
        card.add(metaRow("HALL", movie.hall()));
        card.add(Box.createVerticalStrut(6));
        card.add(metaRow("SEATS", seatsSummaryValue));
        card.add(Box.createVerticalStrut(12));
        card.add(alignedSeparator());
        card.add(Box.createVerticalStrut(12));

        // ---- Ticket breakdown ----------------------------------------------
        var breakdown = buildTicketBreakdownPanel();
        card.add(breakdown);
        card.add(Box.createVerticalStrut(12));
        card.add(alignedSeparator());
        card.add(Box.createVerticalStrut(12));

        // ---- Card Total ----------------------------------------------------
        var totalLbl = muted("TOTAL");
        totalLbl.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: bold -1");
        var totalVal = new JLabel(String.format("%s%.2f", PESO, total));
        totalVal.putClientProperty(FlatClientProperties.STYLE,
                "foreground: " + ACCENT + "; font: bold +8");

        var totalRow = new JPanel(new BorderLayout());
        totalRow.setOpaque(false);
        totalRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        totalRow.add(totalLbl, BorderLayout.WEST);
        totalRow.add(totalVal, BorderLayout.EAST);
        totalRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, totalRow.getPreferredSize().height));
        card.add(totalRow);

        var shell = new JPanel(new BorderLayout());
        shell.setOpaque(false);
        shell.add(card, BorderLayout.NORTH);
        return shell;
    }

    private JPanel buildTicketBreakdownPanel() {
        var panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);

        double basePrice   = Math.max(0, movie.price());
        double studentUnit = roundCents(basePrice * (1.0 - STUDENT_DISCOUNT));
        double seniorUnit  = roundCents(basePrice * (1.0 - SENIOR_DISCOUNT));

        if (regularQty > 0) addBreakdownRow(panel, regularQty + " \u00D7 Regular",      regularQty * basePrice,   false);
        if (studentQty > 0) addBreakdownRow(panel, studentQty + " \u00D7 Student",      studentQty * studentUnit, false);
        if (seniorQty > 0)  addBreakdownRow(panel, seniorQty  + " \u00D7 Senior / PWD", seniorQty  * seniorUnit,  false);
        if (discount > 0) {
            panel.add(Box.createVerticalStrut(4));
            addBreakdownRow(panel, "Discounts saved", -discount, true);
        }
        return panel;
    }

    private static void addBreakdownRow(JPanel container, String label, double amount, boolean isDiscount) {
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
        row.add(left,  BorderLayout.WEST);
        row.add(right, BorderLayout.EAST);
        container.add(row);
        container.add(Box.createVerticalStrut(4));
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
        var barTotalValue = new JLabel(String.format("%s%.2f", PESO, total));
        barTotalValue.putClientProperty(FlatClientProperties.STYLE, "font: bold +8");

        continueBtn.putClientProperty(FlatClientProperties.STYLE,
                "background: " + ACCENT + "; foreground: #FFFFFF; font: bold; margin: "
                        + FIELD_PAD + ",20," + FIELD_PAD + ",20");
        continueBtn.addActionListener(e -> onContinue());
        getRootPane().setDefaultButton(continueBtn);

        var right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 14, 0));
        right.setOpaque(false);
        right.add(totalCap);
        right.add(barTotalValue);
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
    // Seat Selection Logic
    // =========================================================================

    private void onSeatClicked(String code) {
        if (selectedSeats.contains(code)) {
            selectedSeats.remove(code);
            refreshSelectionState(null);
            return;
        }

        if (selectedSeats.size() < requiredSeats) {
            selectedSeats.add(code);
            refreshSelectionState(null);
            return;
        }

        if (requiredSeats == 1) {
            selectedSeats.clear();
            selectedSeats.add(code);
            refreshSelectionState(null);
            return;
        }

        refreshSelectionState("All " + requiredSeats + " seats chosen \u2014 click a selected seat to change");
    }

    private void refreshSelectionState(String overrideHint) {
        for (var entry : seatButtons.entrySet()) {
            entry.getValue().setSelectedSeat(selectedSeats.contains(entry.getKey()));
        }

        String formattedSeats = formattedSelectedSeats();
        if (overrideHint != null) {
            selectionSubtitle.setText(overrideHint);
        } else if (selectedSeats.isEmpty()) {
            selectionSubtitle.setText("0 of " + requiredSeats + " chosen");
        } else {
            selectionSubtitle.setText(selectedSeats.size() + " of " + requiredSeats
                    + " chosen \u00B7 " + formattedSeats);
        }

        boolean complete = selectedSeats.size() == requiredSeats;
        seatsSummaryValue.setText(formattedSeats.isEmpty() ? "\u2014" : formattedSeats);
        seatsSummaryValue.putClientProperty(FlatClientProperties.STYLE,
                complete ? "foreground: " + ACCENT + "; font: bold" : "font: bold");
        continueBtn.setEnabled(complete);
    }

    private List<String> sortedSelectedSeats() {
        List<String> sorted = new ArrayList<>(selectedSeats);
        sorted.sort(SEAT_ORDER);
        return sorted;
    }

    private String formattedSelectedSeats() {
        if (selectedSeats.isEmpty()) return "";
        return String.join(", ", sortedSelectedSeats());
    }

    // =========================================================================
    // Navigation Actions
    // =========================================================================

    private void onBack() {
        new BuyTicketsScreen(currentUser, movie, regularQty, studentQty, seniorQty).setVisible(true);
        dispose();
    }

    private void onContinue() {
        new SnacksScreen(currentUser, movie, regularQty, studentQty, seniorQty,
                discount, total, sortedSelectedSeats(), Map.of()).setVisible(true);
        dispose();
    }

    // =========================================================================
    // Custom Components & Helpers
    // =========================================================================

    private enum SeatLegendKind { AVAILABLE, SELECTED, TAKEN, BLOCKED }

    private enum SeatState { AVAILABLE, TAKEN, BLOCKED }

    /**
     * Curved screen arc + centered "SCREEN" caption matching the cinema stage header.
     */
    private static final class ScreenArcBanner extends JComponent {
        ScreenArcBanner() {
            setOpaque(false);
            var size = new Dimension(580, 42);
            setPreferredSize(size);
            setMaximumSize(new Dimension(720, 42));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int padX = Math.max(24, w / 12);
            int leftX = padX;
            int rightX = w - padX;
            int midX = w / 2;

            // Subtle glow beneath the screen arc
            for (int i = 4; i >= 1; i--) {
                g2.setColor(new Color(0x63, 0x66, 0xF1, 14));
                g2.setStroke(new BasicStroke(i * 2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.draw(new QuadCurve2D.Float(leftX, 16 + i, midX, 2 + i, rightX, 16 + i));
            }

            // Sharp curved screen line
            var grad = new GradientPaint(
                    leftX, 16, new Color(0x63, 0x66, 0xF1, 30),
                    midX,  9,  new Color(0xA5, 0xB4, 0xFC, 235),
                    true
            );
            g2.setPaint(grad);
            g2.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new QuadCurve2D.Float(leftX, 16, midX, 2, rightX, 16));

            // Tracked "SCREEN" label
            g2.setFont(getFont().deriveFont(Font.BOLD, 11f));
            Color captionColor = UIManager.getColor("Label.disabledForeground");
            g2.setColor(captionColor != null ? captionColor : new Color(0x8E, 0x8E, 0xA0));
            String caption = "S C R E E N";
            FontMetrics fm = g2.getFontMetrics();
            int tx = (w - fm.stringWidth(caption)) / 2;
            g2.drawString(caption, tx, 34);
            g2.dispose();
        }
    }

    /**
     * Custom-painted seat tile supporting Available, Selected, Taken, and Blocked (red) states.
     */
    private static final class SeatButton extends JButton {
        private final String colText;
        private final SeatState fixedState;
        private boolean selectedSeat;

        SeatButton(String seatCode, String colText, SeatState fixedState, int width, int height) {
            super(colText);
            this.colText = colText;
            this.fixedState = fixedState;
            boolean locked = fixedState != SeatState.AVAILABLE;

            var dim = new Dimension(width, height);
            setPreferredSize(dim);
            setMinimumSize(dim);
            setMaximumSize(dim);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setFocusable(!locked);
            setEnabled(!locked);
            setRolloverEnabled(!locked);
            setCursor(locked ? Cursor.getDefaultCursor() : Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            String tipState = switch (fixedState) {
                case TAKEN   -> "Taken";
                case BLOCKED -> "Blocked";
                case AVAILABLE -> "Available";
            };
            setToolTipText("Seat " + seatCode + " \u2014 " + tipState);
            setFont(getFont().deriveFont(Font.BOLD, 12f));
        }

        void setSelectedSeat(boolean selected) {
            if (fixedState != SeatState.AVAILABLE || this.selectedSeat == selected) return;
            this.selectedSeat = selected;
            setToolTipText(getToolTipText().replace("Available", "").replace("Selected", "").replaceAll(" \u2014 $", "")
                    + " \u2014 " + (selected ? "Selected" : "Available"));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            int arc = 9;

            if (fixedState == SeatState.BLOCKED) {
                g2.setColor(COLOR_BLOCKED_BG);
                g2.fillRoundRect(0, 0, w, h, arc, arc);
                g2.setColor(COLOR_BLOCKED_BORDER);
                g2.setStroke(new BasicStroke(1.3f));
                g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
                g2.setColor(COLOR_BLOCKED_MARK);
                g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(9, 8, w - 10, h - 9);
                g2.drawLine(w - 10, 8, 9, h - 9);
            } else if (fixedState == SeatState.TAKEN) {
                g2.setColor(COLOR_TAKEN_BG);
                g2.fillRoundRect(0, 0, w, h, arc, arc);
                g2.setColor(COLOR_TAKEN_BORDER);
                g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
                g2.setColor(COLOR_TAKEN_SLASH);
                g2.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(9, 8, w - 10, h - 9);
            } else if (selectedSeat) {
                g2.setColor(COLOR_ACCENT);
                g2.fillRoundRect(0, 0, w, h, arc, arc);
                g2.setColor(COLOR_ACCENT_LIGHT);
                g2.setStroke(new BasicStroke(1.4f));
                g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);

                g2.setColor(Color.WHITE);
                drawCenteredText(g2, w, h);
            } else {
                boolean hover = getModel().isRollover();
                g2.setColor(hover ? COLOR_FREE_HOVER : COLOR_FREE_BG);
                g2.fillRoundRect(0, 0, w, h, arc, arc);
                g2.setColor(hover ? COLOR_ACCENT : COLOR_FREE_BORDER);
                g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);

                g2.setColor(new Color(0xDC, 0xDC, 0xE8));
                drawCenteredText(g2, w, h);
            }

            g2.dispose();
        }

        private void drawCenteredText(Graphics2D g2, int w, int h) {
            g2.setFont(getFont());
            FontMetrics fm = g2.getFontMetrics();
            int x = (w - fm.stringWidth(colText)) / 2;
            int y = (h - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(colText, x, y);
        }
    }

    private static final Comparator<String> SEAT_ORDER = (a, b) -> {
        int rowCmp = Character.compare(a.charAt(0), b.charAt(0));
        if (rowCmp != 0) return rowCmp;
        return Integer.compare(parseCol(a), parseCol(b));
    };

    private static int parseCol(String seatCode) {
        try {
            return Integer.parseInt(seatCode.substring(1));
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            return 0;
        }
    }

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static JPanel metaRow(String key, String value) {
        var v = new JLabel(value == null || value.isBlank() ? "\u2014" : value);
        v.putClientProperty(FlatClientProperties.STYLE, "font: bold");
        return metaRow(key, v);
    }

    private static JPanel metaRow(String key, JLabel valueLabel) {
        var k = muted(key);
        k.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: bold -1");

        var r = new JPanel(new BorderLayout(10, 0));
        r.setOpaque(false);
        r.setAlignmentX(Component.LEFT_ALIGNMENT);
        r.add(k, BorderLayout.WEST);
        valueLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        r.add(valueLabel, BorderLayout.CENTER);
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

    public static void main(String[] args) {
        Database.init();
        installTheme();
        SwingUtilities.invokeLater(() -> new SeatSelectionScreen().setVisible(true));
    }
}
