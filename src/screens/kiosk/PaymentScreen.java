package screens.kiosk;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.ui.FlatLineBorder;
import db.Database;
import model.Account;
import model.Booking;
import model.Movie;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Payment screen — the final step of the kiosk booking flow after {@link SnacksScreen}.
 * Offers mock {@code Card} and {@code Phone Wallet} payment options (without requesting
 * external credentials), saves the confirmed booking to SQLite, and returns to {@link HomeScreen}.
 *
 * Requires FlatLaf (com.formdev:flatlaf) and Java 17+.
 */
public class PaymentScreen extends JFrame {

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

    private static final Color CARD_BG       = new Color(0x2D, 0x2F, 0x34);
    private static final Color CARD_BG_HOVER = new Color(0x34, 0x36, 0x3E);
    private static final Color CARD_BG_SEL   = new Color(0x31, 0x32, 0x46);
    private static final Color ACCENT_COL    = Color.decode(ACCENT);

    private record PaymentMethodOption(String name, String subtitle) {}

    private static final List<PaymentMethodOption> METHODS = List.of(
            new PaymentMethodOption("Card",         "Credit or debit card \u00B7 Instant confirmation"),
            new PaymentMethodOption("Phone Wallet", "GCash, Maya, or mobile wallet \u00B7 Instant confirmation")
    );

    private final Account currentUser;
    private final Movie movie;
    private final int regularQty;
    private final int studentQty;
    private final int seniorQty;
    private final double discount;
    private final double ticketTotal;
    private final List<String> selectedSeats;
    private final Map<String, Integer> selectedSnacks;
    private final List<SnackLine> snackLines;
    private final double snacksTotal;
    private final double grandTotal;

    private String selectedMethod = null;
    private final Map<String, MethodCardRefs> methodCards = new LinkedHashMap<>();

    private final JLabel methodSummaryValue = new JLabel("\u2014");
    private final JButton payBtn            = new JButton("Confirm & Pay \u2192");

    public record SnackLine(String name, int qty, double lineTotal) {}

    public PaymentScreen() {
        this(Database.getDefaultAccountByRole(Database.ROLE_USER),
                defaultPreviewMovie(), 2, 0, 0, 0.0, defaultPreviewTotal(2),
                List.of("A5", "A6"), Map.of(), List.of(), 0.0);
    }

    public PaymentScreen(
            Account currentUser,
            Movie movie,
            int regularQty,
            int studentQty,
            int seniorQty,
            double discount,
            double ticketTotal,
            List<String> selectedSeats,
            Map<String, Integer> selectedSnacks,
            List<SnackLine> snackLines,
            double snacksTotal
    ) {
        super("Lumen Cinema \u2014 Payment");
        this.currentUser    = currentUser;
        this.movie          = movie != null ? movie : defaultPreviewMovie();
        this.regularQty     = Math.max(0, regularQty);
        this.studentQty     = Math.max(0, studentQty);
        this.seniorQty      = Math.max(0, seniorQty);
        this.discount       = Math.max(0, discount);
        this.ticketTotal    = Math.max(0, ticketTotal);
        this.selectedSeats  = selectedSeats != null ? List.copyOf(selectedSeats) : List.of();
        this.selectedSnacks = selectedSnacks != null ? Map.copyOf(selectedSnacks) : Map.of();
        this.snackLines     = snackLines != null ? List.copyOf(snackLines) : List.of();
        this.snacksTotal    = Math.max(0, snacksTotal);
        this.grandTotal     = roundCents(this.ticketTotal + this.snacksTotal);

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setContentPane(buildRoot());
        setSize(1120, 700);
        setMinimumSize(new Dimension(880, 580));
        setLocationRelativeTo(null);
        refreshMethodSelection();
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

        var heading = title("Payment");
        var sub = muted("Choose a payment method to complete your booking");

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
        var methodsPane = buildMethodsPane();

        var summaryWrap = new JPanel(new BorderLayout());
        summaryWrap.setOpaque(false);
        summaryWrap.add(buildSummaryCard(), BorderLayout.NORTH);

        var body = new JPanel(new BorderLayout(32, 0));
        body.setBorder(new EmptyBorder(24, 24, 24, 24));
        body.add(methodsPane, BorderLayout.CENTER);
        body.add(summaryWrap, BorderLayout.EAST);
        return body;
    }

    private JPanel buildMethodsPane() {
        var stack = new JPanel();
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setOpaque(false);

        var sectionTitle = new JLabel("Payment Method");
        sectionTitle.putClientProperty(FlatClientProperties.STYLE, "font: bold +4");
        sectionTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        stack.add(sectionTitle);
        stack.add(Box.createVerticalStrut(4));

        var sectionSub = muted("Select how you would like to pay");
        sectionSub.setAlignmentX(Component.LEFT_ALIGNMENT);
        stack.add(sectionSub);
        stack.add(Box.createVerticalStrut(18));

        for (PaymentMethodOption opt : METHODS) {
            MethodCardRefs refs = createMethodCard(opt);
            methodCards.put(opt.name(), refs);
            refs.card().setAlignmentX(Component.LEFT_ALIGNMENT);
            stack.add(refs.card());
            stack.add(Box.createVerticalStrut(12));
        }

        stack.add(Box.createVerticalStrut(8));
        var hint = muted("Instant kiosk confirmation \u2014 no external login or card entry required.");
        hint.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: -1");
        hint.setAlignmentX(Component.LEFT_ALIGNMENT);
        stack.add(hint);

        var wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.add(stack, BorderLayout.NORTH);
        return wrap;
    }

    private MethodCardRefs createMethodCard(PaymentMethodOption opt) {
        var state = new MethodState();

        var card = new JPanel(new BorderLayout(16, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color bg = state.selected ? CARD_BG_SEL : (state.hovered ? CARD_BG_HOVER : CARD_BG);
                g2.setColor(bg);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), ARC, ARC));
                g2.dispose();
                super.paintComponent(g);
            }
        };
        card.setOpaque(false);
        card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        card.setBorder(new FlatLineBorder(
                new Insets(18, 20, 18, 20),
                UIManager.getColor("Component.borderColor"), 1, ARC));

        var radio = new RadioDot(state);

        var nameLbl = new JLabel(opt.name());
        nameLbl.putClientProperty(FlatClientProperties.STYLE, "font: bold +3");

        var subLbl = muted(opt.subtitle());

        var textCol = new JPanel();
        textCol.setLayout(new BoxLayout(textCol, BoxLayout.Y_AXIS));
        textCol.setOpaque(false);
        nameLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        subLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        textCol.add(nameLbl);
        textCol.add(Box.createVerticalStrut(4));
        textCol.add(subLbl);

        var statusPill = new JLabel("Selected");
        statusPill.putClientProperty(FlatClientProperties.STYLE,
                "foreground: " + ACCENT + "; font: bold -1");
        statusPill.setVisible(false);

        card.add(radio,      BorderLayout.WEST);
        card.add(textCol,    BorderLayout.CENTER);
        card.add(statusPill, BorderLayout.EAST);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));

        card.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                state.hovered = true;
                card.repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                state.hovered = false;
                card.repaint();
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                selectMethod(opt.name());
            }
        });

        return new MethodCardRefs(card, radio, statusPill, state);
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

        // ---- Showtime, Seats & Payment metadata ----------------------------
        String seatsText = selectedSeats.isEmpty() ? "\u2014" : String.join(", ", selectedSeats);
        card.add(metaRow("DATE",    movie.showDate()));
        card.add(Box.createVerticalStrut(6));
        card.add(metaRow("TIME",    movie.showTime()));
        card.add(Box.createVerticalStrut(6));
        card.add(metaRow("HALL",    movie.hall()));
        card.add(Box.createVerticalStrut(6));
        card.add(metaRow("SEATS",   seatsText));
        card.add(Box.createVerticalStrut(6));
        card.add(metaRow("PAYMENT", methodSummaryValue));
        card.add(Box.createVerticalStrut(12));
        card.add(alignedSeparator());
        card.add(Box.createVerticalStrut(12));

        // ---- Breakdown (Tickets + Snacks) ----------------------------------
        card.add(buildBreakdownPanel());
        card.add(Box.createVerticalStrut(12));
        card.add(alignedSeparator());
        card.add(Box.createVerticalStrut(12));

        // ---- Card Total ----------------------------------------------------
        var totalLbl = muted("TOTAL");
        totalLbl.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: bold -1");
        var totalVal = new JLabel(String.format("%s%.2f", PESO, grandTotal));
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

    private JPanel buildBreakdownPanel() {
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
        if (discount > 0)   addBreakdownRow(panel, "Discounts saved", -discount, true);

        if (!snackLines.isEmpty()) {
            panel.add(Box.createVerticalStrut(4));
            for (SnackLine line : snackLines) {
                addBreakdownRow(panel, line.qty() + " \u00D7 " + line.name(), line.lineTotal(), false);
            }
        } else {
            var noSnacks = muted("No snacks added");
            noSnacks.setAlignmentX(Component.LEFT_ALIGNMENT);
            panel.add(Box.createVerticalStrut(2));
            panel.add(noSnacks);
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

        var row = new JPanel(new BorderLayout(8, 0));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.add(left,  BorderLayout.CENTER);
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
        var barTotalValue = new JLabel(String.format("%s%.2f", PESO, grandTotal));
        barTotalValue.putClientProperty(FlatClientProperties.STYLE, "font: bold +8");

        payBtn.putClientProperty(FlatClientProperties.STYLE,
                "background: " + ACCENT + "; foreground: #FFFFFF; font: bold; margin: "
                        + FIELD_PAD + ",20," + FIELD_PAD + ",20");
        payBtn.addActionListener(e -> onConfirmPay());
        getRootPane().setDefaultButton(payBtn);

        var right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 14, 0));
        right.setOpaque(false);
        right.add(totalCap);
        right.add(barTotalValue);
        right.add(payBtn);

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
    // Selection & Payment Actions
    // =========================================================================

    public void selectMethod(String methodName) {
        this.selectedMethod = methodName;
        refreshMethodSelection();
    }

    private void refreshMethodSelection() {
        Color defaultBorder = UIManager.getColor("Component.borderColor");
        for (var entry : methodCards.entrySet()) {
            boolean selected = entry.getKey().equals(selectedMethod);
            MethodCardRefs refs = entry.getValue();
            refs.state().selected = selected;
            refs.statusPill().setVisible(selected);
            refs.card().setBorder(new FlatLineBorder(
                    new Insets(18, 20, 18, 20),
                    selected ? ACCENT_COL : defaultBorder,
                    selected ? 1.8f : 1f,
                    ARC));
            refs.card().repaint();
            refs.radio().repaint();
        }

        boolean hasMethod = selectedMethod != null;
        methodSummaryValue.setText(hasMethod ? selectedMethod : "\u2014");
        methodSummaryValue.putClientProperty(FlatClientProperties.STYLE,
                hasMethod ? "foreground: " + ACCENT + "; font: bold" : "font: bold");
        payBtn.setEnabled(hasMethod);
    }

    private void onBack() {
        new SnacksScreen(currentUser, movie, regularQty, studentQty, seniorQty,
                discount, ticketTotal, selectedSeats, selectedSnacks).setVisible(true);
        dispose();
    }

    private void onConfirmPay() {
        if (selectedMethod == null) return;

        Account payer = currentUser != null
                ? currentUser
                : Database.getDefaultAccountByRole(Database.ROLE_USER);

        String seatsText   = selectedSeats.isEmpty() ? "\u2014" : String.join(", ", selectedSeats);
        String ticketTypes = formattedTicketTypes();
        String snacksText  = formattedSnacksSummary();
        int seatCount      = Math.max(1, regularQty + studentQty + seniorQty);

        String bookingCode = "LMN-PREVIEW";
        if (movie.id() > 0 && payer != null && payer.id() > 0) {
            try {
                Booking created = Database.createBooking(
                        payer.id(),
                        movie.id(),
                        seatsText,
                        ticketTypes,
                        seatCount,
                        snacksText,
                        discount,
                        grandTotal,
                        selectedMethod,
                        0.0,
                        Database.BOOKING_PAID
                );
                if (created != null) bookingCode = created.code();
            } catch (RuntimeException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(),
                        "Could Not Complete Booking", JOptionPane.ERROR_MESSAGE);
                return;
            }
        }

        var receipt = new StringBuilder();
        receipt.append("Payment confirmed! Enjoy your movie.\n\n");
        receipt.append("Booking Code: ").append(bookingCode).append("\n");
        receipt.append("Movie: ").append(movie.title()).append(" (").append(movie.format()).append(")\n");
        receipt.append("Schedule: ").append(movie.showDate()).append(" at ").append(movie.showTime())
               .append(" \u00B7 ").append(movie.hall()).append("\n");
        receipt.append("Seats: ").append(seatsText).append("\n");
        if (!snacksText.isEmpty()) {
            receipt.append("Snacks: ").append(snacksText).append("\n");
        }
        receipt.append("Payment Method: ").append(selectedMethod).append("\n");
        receipt.append(String.format("Amount Paid: %s%.2f", PESO, grandTotal));

        JOptionPane.showMessageDialog(this, receipt.toString(),
                "Booking Confirmed", JOptionPane.INFORMATION_MESSAGE);

        new HomeScreen(payer).setVisible(true);
        dispose();
    }

    private String formattedTicketTypes() {
        List<String> parts = new ArrayList<>();
        if (regularQty > 0) parts.add(regularQty + "x Regular");
        if (studentQty > 0) parts.add(studentQty + "x Student");
        if (seniorQty > 0)  parts.add(seniorQty + "x Senior/PWD");
        return String.join(", ", parts);
    }

    private String formattedSnacksSummary() {
        List<String> parts = new ArrayList<>();
        for (SnackLine line : snackLines) {
            if (line.qty() > 0) parts.add(line.qty() + "x " + line.name());
        }
        return String.join(", ", parts);
    }

    // =========================================================================
    // Custom Components & Helpers
    // =========================================================================

    private static final class MethodState {
        boolean selected;
        boolean hovered;
    }

    private static final class RadioDot extends JComponent {
        private final MethodState state;

        RadioDot(MethodState state) {
            this.state = state;
            var dim = new Dimension(20, 20);
            setPreferredSize(dim);
            setMinimumSize(dim);
            setMaximumSize(dim);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int s = 18;
            int x = (getWidth() - s) / 2;
            int y = (getHeight() - s) / 2;

            if (state.selected) {
                g2.setColor(ACCENT_COL);
                g2.fillOval(x, y, s, s);
                g2.setColor(Color.WHITE);
                g2.fillOval(x + 5, y + 5, s - 10, s - 10);
            } else {
                g2.setColor(new Color(0x6E, 0x6E, 0x82));
                g2.setStroke(new BasicStroke(1.6f));
                g2.drawOval(x + 1, y + 1, s - 2, s - 2);
            }
            g2.dispose();
        }
    }

    private record MethodCardRefs(JPanel card, RadioDot radio, JLabel statusPill, MethodState state) {}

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
        SwingUtilities.invokeLater(() -> new PaymentScreen().setVisible(true));
    }
}
