package screens.kiosk;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatLineBorder;
import db.Database;
import model.Account;
import model.Booking;
import utils.Pricing;
import utils.Theme;
import utils.TicketView;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Ticket screen — shows one ticket per seat in a sideways scrolling row.
 * Opened after payment, and from {@link MyBookingsScreen} to view a past booking.
 *
 * Bookings store how many of each ticket type were bought, not which seat got
 * which type, so the types are handed out to the seats in order.
 *
 * Requires FlatLaf (com.formdev:flatlaf) and Java 17+.
 */
public class TicketScreen extends JFrame {

    private static final int TICKET_ROW_H = 286;

    private final Account currentUser;
    private final Booking booking;
    private final boolean fromHistory;
    private final List<Booking> tickets;

    private final JLabel clock = Theme.muted("");
    private final javax.swing.Timer clockTimer;

    public TicketScreen() {
        this(Database.getDefaultAccountByRole(Database.ROLE_USER), previewBooking(), false);
    }

    public TicketScreen(Account currentUser, Booking booking) {
        this(currentUser, booking, false);
    }

    public TicketScreen(Account currentUser, Booking booking, boolean fromHistory) {
        super("Lumen Cinema \u2014 Tickets");
        this.currentUser = currentUser;
        this.booking = booking;
        this.fromHistory = fromHistory;
        this.tickets = splitBySeat(booking);

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setContentPane(buildRoot());
        setSize(1280, 760);
        setMinimumSize(new Dimension(880, 620));
        setLocationRelativeTo(null);
        Theme.fullscreen(this);

        updateClock();
        clockTimer = new javax.swing.Timer(1000, e -> updateClock());
        clockTimer.start();
    }

    @Override
    public void dispose() {
        if (clockTimer != null) clockTimer.stop();
        super.dispose();
    }

    // =========================================================================
    // Layout
    // =========================================================================

    private JPanel buildRoot() {
        var body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(new EmptyBorder(20, 24, 20, 24));

        addSection(body, buildHeading(), 0);
        addSection(body, buildTicketRow(), 20);
        addSection(body, buildInfoBox(), 16);
        addSection(body, buildButtonRow(), 20);

        var bodyWrap = new JPanel(new BorderLayout());
        bodyWrap.add(body, BorderLayout.NORTH);

        var root = new JPanel(new BorderLayout());
        root.add(buildTopBar(), BorderLayout.NORTH);
        root.add(bodyWrap, BorderLayout.CENTER);
        return root;
    }

    private static void addSection(JPanel body, JComponent section, int topGap) {
        section.setAlignmentX(Component.LEFT_ALIGNMENT);
        section.setMaximumSize(new Dimension(Integer.MAX_VALUE, section.getPreferredSize().height));
        body.add(Box.createVerticalStrut(topGap));
        body.add(section);
    }

    private JPanel buildTopBar() {
        var brand = new JLabel("LUMEN");
        brand.putClientProperty(FlatClientProperties.STYLE,
                "foreground: " + Theme.ACCENT + "; font: bold +12");

        var left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.add(brand);
        left.add(Box.createHorizontalStrut(12));
        left.add(Theme.muted("CINEMA \u00B7 SELF-SERVICE"));

        clock.putClientProperty(FlatClientProperties.STYLE, "foreground: " + Theme.TEXT + "; font: bold +2");

        var bar = new JPanel(new BorderLayout(16, 0));
        bar.setBorder(new EmptyBorder(14, 24, 14, 24));
        bar.add(left, BorderLayout.WEST);
        bar.add(clock, BorderLayout.EAST);

        var wrapper = new JPanel(new BorderLayout());
        wrapper.add(bar, BorderLayout.CENTER);
        wrapper.add(new JSeparator(), BorderLayout.SOUTH);
        return wrapper;
    }

    private JPanel buildHeading() {
        boolean cancelled = Database.BOOKING_CANCELLED.equalsIgnoreCase(booking.status());
        int count = tickets.size();
        String countText = count + (count == 1 ? " ticket" : " tickets");

        String eyebrowText;
        String titleText;
        String subText;
        if (fromHistory) {
            eyebrowText = cancelled ? "BOOKING CANCELLED" : "MY BOOKINGS";
            titleText = "YOUR TICKETS";
            subText = countText + (cancelled ? " cancelled." : " for this booking.");
        } else {
            eyebrowText = "PAYMENT COMPLETE";
            titleText = "TAKE YOUR TICKETS";
            subText = countText + " ready. Collect them from the slot below the screen.";
        }

        var eyebrow = new JLabel(eyebrowText);
        eyebrow.putClientProperty(FlatClientProperties.STYLE,
                "foreground: " + (cancelled ? Theme.ERROR : Theme.ACCENT) + "; font: bold");

        var title = new JLabel(titleText);
        title.putClientProperty(FlatClientProperties.STYLE, "font: bold +28");

        var left = new JPanel();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.add(eyebrow);
        left.add(Box.createVerticalStrut(10));
        left.add(title);
        left.add(Box.createVerticalStrut(2));
        left.add(Theme.muted(subText));

        var codeCaption = Theme.muted("BOOKING CODE");
        var code = new JLabel(booking.code());
        code.putClientProperty(FlatClientProperties.STYLE,
                "foreground: " + Theme.ACCENT + "; font: bold +14");

        var codeStack = new JPanel(new GridLayout(0, 1, 0, 2));
        codeStack.add(codeCaption);
        codeStack.add(code);

        var right = new JPanel(new BorderLayout());
        right.add(codeStack, BorderLayout.SOUTH);

        var heading = new JPanel(new BorderLayout(24, 0));
        heading.add(left, BorderLayout.WEST);
        heading.add(right, BorderLayout.EAST);
        return heading;
    }

    private JScrollPane buildTicketRow() {
        var row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        for (int i = 0; i < tickets.size(); i++) {
            if (i > 0) row.add(Box.createHorizontalStrut(18));
            row.add(new TicketView(tickets.get(i)));
        }

        var scroll = new JScrollPane(row,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setBorder(null);
        scroll.getHorizontalScrollBar().setUnitIncrement(40);
        scroll.setPreferredSize(new Dimension(0, TICKET_ROW_H));
        scroll.setMinimumSize(new Dimension(0, TICKET_ROW_H));
        return scroll;
    }

    private JPanel buildInfoBox() {
        var box = new JPanel();
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setBorder(new FlatLineBorder(
                new Insets(12, 18, 12, 18),
                UIManager.getColor("Component.borderColor"), 1, Theme.ARC));

        if (booking.snacks() != null && !booking.snacks().isBlank()) {
            box.add(infoLine("Snacks to collect at the candy bar: " + booking.snacks() + "."));
            box.add(Box.createVerticalStrut(4));
        }

        var payment = new StringBuilder();
        payment.append("Payment method: ").append(booking.paymentMethod());
        if (booking.discount() > 0) {
            payment.append("  \u00B7  Discount: -").append(Pricing.money(booking.discount()));
        }
        if (booking.paymentFee() > 0) {
            payment.append("  \u00B7  Payment fee: ").append(Pricing.money(booking.paymentFee()));
        }
        payment.append("  \u00B7  Amount paid: ").append(Pricing.money(booking.total()));
        box.add(infoLine(payment.toString()));

        if (fromHistory) {
            box.add(Box.createVerticalStrut(4));
            box.add(infoLine("Status: " + booking.status() + "  \u00B7  Booked at: " + booking.soldAt()));
        }
        return box;
    }

    private static JLabel infoLine(String text) {
        String safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return Theme.muted("<html><body style='width: 800px'>" + safe + "</body></html>");
    }

    private JPanel buildButtonRow() {
        var button = new JButton(fromHistory ? "\u2190 Back" : "Finish");
        button.putClientProperty(FlatClientProperties.STYLE,
                "background: " + Theme.ACCENT + "; foreground: #FFFFFF; font: bold +6; margin: 18,40,18,40");
        button.addActionListener(e -> onDone());
        getRootPane().setDefaultButton(button);

        var row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.add(button);
        return row;
    }

    // =========================================================================
    // Actions & helpers
    // =========================================================================

    private void onDone() {
        if (fromHistory) {
            new MyBookingsScreen(currentUser).setVisible(true);
        } else {
            new HomeScreen(currentUser).setVisible(true);
        }
        dispose();
    }

    private void updateClock() {
        clock.setText(LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)));
    }

    /** Turns one booking into one single-seat copy per seat, used only for drawing. */
    private static List<Booking> splitBySeat(Booking b) {
        List<String> types = new ArrayList<>();
        String rawTypes = b.ticketTypes() == null ? "" : b.ticketTypes();
        for (String part : rawTypes.split(",")) {
            String[] pieces = part.trim().split("x ", 2); // e.g. "2x Student"
            if (pieces.length != 2) continue;
            String type = pieces[1].equals("Regular") ? "Adult" : pieces[1];
            try {
                int qty = Integer.parseInt(pieces[0]);
                for (int i = 0; i < qty; i++) types.add(type);
            } catch (NumberFormatException ignored) {
                // skip text that is not in the "2x Type" form
            }
        }

        List<Booking> out = new ArrayList<>();
        for (String seat : b.seats().split(",")) {
            if (seat.isBlank()) continue;
            String type = out.size() < types.size() ? types.get(out.size()) : "";
            out.add(new Booking(b.id(), b.code(), b.accountId(), b.accountSerial(), b.customerName(),
                    b.movieId(), b.movieTitle(), b.showDate(), b.showTime(), b.hall(), b.format(),
                    seat.trim(), type, 1, b.snacks(), b.discount(), b.total(),
                    b.paymentMethod(), b.paymentFee(), b.status(), b.soldAt()));
        }
        return out;
    }

    private static Booking previewBooking() {
        return new Booking(0, "LMN-PREVIEW", 0, "", "", 0, "Sample Movie",
                LocalDate.now().toString(), "21:20", "Cinema 1", "Regular",
                "F2, F3, F4, F5, F6", "2x Regular, 2x Student, 1x Senior/PWD", 5,
                "3x Regular Popcorn", 0.0, 1500.0, "Card", 0.0, Database.BOOKING_PAID, "");
    }

    public static void main(String[] args) {
        Database.init();
        Theme.install();
        SwingUtilities.invokeLater(() -> new TicketScreen().setVisible(true));
    }
}