package screens.kiosk;

import com.formdev.flatlaf.FlatClientProperties;
import db.Database;
import model.Account;
import model.Booking;
import utils.Pricing;
import utils.Theme;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumnModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;

/**
 * My Bookings screen — displays the logged-in customer's booking history in a
 * styled table with full receipt inspection on double-click or button click.
 *
 * Requires FlatLaf (com.formdev:flatlaf) and Java 17+.
 */
public class MyBookingsScreen extends JFrame {

    private static final String VIEW_EMPTY = "empty";
    private static final String VIEW_TABLE = "table";

    private final Account currentUser;
    private List<Booking> bookings = List.of();

    private final CardLayout viewLayout = new CardLayout();
    private final JPanel viewPanel = new JPanel(viewLayout);

    private final DefaultTableModel bookingsModel = createModel(
            "Code", "Movie", "Date", "Time", "Seats", "Snacks", "Total", "Payment");
    private final JTable bookingsTable = createTable(bookingsModel);

    private final JLabel subtitleLabel = Theme.muted("Your ticket and snack booking history");
    private final JLabel summaryLabel = Theme.muted("0 bookings");
    private final JButton viewDetailsBtn = Theme.padded(new JButton("View Details"));

    public MyBookingsScreen() {
        this(Database.getDefaultAccountByRole(Database.ROLE_USER));
    }

    public MyBookingsScreen(Account currentUser) {
        super("Lumen Cinema \u2014 My Bookings");
        this.currentUser = currentUser;

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setContentPane(buildRoot());
        setSize(1080, 680);
        setMinimumSize(new Dimension(760, 520));
        setLocationRelativeTo(null);
        Theme.fullscreen(this);

        refreshFromDb();
    }

    // =========================================================================
    // Layout
    // =========================================================================

    private JPanel buildRoot() {
        var root = new JPanel(new BorderLayout());
        root.add(buildTopBar(), BorderLayout.NORTH);
        root.add(buildCenter(), BorderLayout.CENTER);
        root.add(buildFooter(), BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildTopBar() {
        var bar = new JPanel(new BorderLayout(16, 0));
        bar.setBorder(new EmptyBorder(16, 24, 16, 24));

        var brand = new JLabel("LUMEN CINEMA");
        brand.putClientProperty(FlatClientProperties.STYLE,
                "foreground: " + Theme.ACCENT + "; font: bold");

        var heading = Theme.title("My Bookings");
        brand.setAlignmentX(Component.LEFT_ALIGNMENT);
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        subtitleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        var left = new JPanel();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setOpaque(false);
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

    private JPanel buildCenter() {
        // ---- Empty state ------------------------------------------------
        var emptyIcon = new JLabel("\uD83C\uDF9F"); // 🎟
        emptyIcon.putClientProperty(FlatClientProperties.STYLE, "font: bold +24");
        emptyIcon.setHorizontalAlignment(SwingConstants.CENTER);

        var emptyHeading = Theme.muted("No Bookings Yet");
        emptyHeading.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: bold +4");
        emptyHeading.setHorizontalAlignment(SwingConstants.CENTER);

        var emptyHint = Theme.muted("Your confirmed movie tickets and snack orders will appear here.");
        emptyHint.setHorizontalAlignment(SwingConstants.CENTER);

        var browseBtn = Theme.primary("Browse Movies");
        browseBtn.addActionListener(e -> onBuyTickets());

        var emptyPanel = new JPanel(new GridBagLayout());
        var gc = new GridBagConstraints();
        gc.gridx = 0;
        gc.gridy = GridBagConstraints.RELATIVE;
        gc.insets = new Insets(6, 0, 6, 0);
        emptyPanel.add(emptyIcon, gc);
        emptyPanel.add(emptyHeading, gc);
        emptyPanel.add(emptyHint, gc);
        gc.insets = new Insets(16, 0, 0, 0);
        emptyPanel.add(browseBtn, gc);

        // ---- Table state ------------------------------------------------
        configureColumnWidths(bookingsTable.getColumnModel());
        bookingsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateDetailsButtonState();
            }
        });
        bookingsTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && bookingsTable.getSelectedRow() >= 0) {
                    showSelectedBookingDetails();
                }
            }
        });

        var scroll = new JScrollPane(bookingsTable);
        scroll.setBorder(BorderFactory.createLineBorder(UIManager.getColor("Component.borderColor")));

        var tablePanel = new JPanel(new BorderLayout());
        tablePanel.setBorder(new EmptyBorder(20, 24, 20, 24));
        tablePanel.add(scroll, BorderLayout.CENTER);

        viewPanel.add(emptyPanel, VIEW_EMPTY);
        viewPanel.add(tablePanel, VIEW_TABLE);
        viewLayout.show(viewPanel, VIEW_EMPTY);
        return viewPanel;
    }

    private JPanel buildFooter() {
        var bar = new JPanel(new BorderLayout(16, 0));
        bar.setBorder(new EmptyBorder(14, 24, 14, 24));

        var hint = Theme.muted("Double-click a row to view full booking details");
        var left = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 0));
        left.setOpaque(false);
        left.add(summaryLabel);
        left.add(hint);

        viewDetailsBtn.setEnabled(false);
        viewDetailsBtn.addActionListener(e -> showSelectedBookingDetails());

        var buyTicketsBtn = Theme.primary("Buy Tickets");
        buyTicketsBtn.addActionListener(e -> onBuyTickets());

        var right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        right.setOpaque(false);
        right.add(viewDetailsBtn);
        right.add(buyTicketsBtn);

        bar.add(left, BorderLayout.WEST);
        bar.add(right, BorderLayout.EAST);

        var wrapper = new JPanel(new BorderLayout());
        wrapper.add(new JSeparator(), BorderLayout.NORTH);
        wrapper.add(bar, BorderLayout.CENTER);
        return wrapper;
    }

    // =========================================================================
    // Data loading & actions
    // =========================================================================

    public void refreshFromDb() {
        bookingsModel.setRowCount(0);

        if (currentUser == null) {
            bookings = List.of();
            subtitleLabel.setText("No active user session");
            summaryLabel.setText("0 bookings");
            viewLayout.show(viewPanel, VIEW_EMPTY);
            updateDetailsButtonState();
            return;
        }

        String fullName = (currentUser.firstName() + " " + currentUser.lastName()).trim();
        subtitleLabel.setText(fullName.isEmpty()
                ? "Your ticket and snack booking history"
                : "Booking history for " + fullName);

        bookings = Database.getBookingsByAccount(currentUser.id());
        if (bookings.isEmpty()) {
            summaryLabel.setText("0 bookings");
            viewLayout.show(viewPanel, VIEW_EMPTY);
            updateDetailsButtonState();
            return;
        }

        double totalSpent = 0.0;
        for (Booking b : bookings) {
            bookingsModel.addRow(new Object[] {
                    displayOrDash(b.code()),
                    displayOrDash(b.movieTitle()),
                    displayOrDash(b.showDate()),
                    displayOrDash(b.showTime()),
                    displayOrDash(b.seats()),
                    displayOrDash(b.snacks()),
                    Pricing.money(b.total()),
                    displayOrDash(b.paymentMethod())
            });
            if (!Database.BOOKING_CANCELLED.equalsIgnoreCase(b.status())) {
                totalSpent += b.total();
            }
        }

        int count = bookings.size();
        summaryLabel.setText(String.format("%d %s \u00B7 Total spent: %s",
                count, count == 1 ? "booking" : "bookings", Pricing.money(totalSpent)));
        viewLayout.show(viewPanel, VIEW_TABLE);
        updateDetailsButtonState();
    }

    private void updateDetailsButtonState() {
        viewDetailsBtn.setEnabled(!bookings.isEmpty() && bookingsTable.getSelectedRow() >= 0);
    }

    private void showSelectedBookingDetails() {
        int viewRow = bookingsTable.getSelectedRow();
        if (viewRow < 0) return;

        int modelRow = bookingsTable.convertRowIndexToModel(viewRow);
        if (modelRow < 0 || modelRow >= bookings.size()) return;

        Booking b = bookings.get(modelRow);
        var details = new StringBuilder();
        details.append("Booking Code: ").append(displayOrDash(b.code())).append("\n");
        details.append("Status: ").append(displayOrDash(b.status())).append("\n\n");
        details.append("Movie: ").append(displayOrDash(b.movieTitle()));
        if (b.format() != null && !b.format().isBlank()) {
            details.append(" (").append(b.format()).append(")");
        }
        details.append("\n");
        details.append("Schedule: ").append(displayOrDash(b.showDate()))
               .append(" at ").append(displayOrDash(b.showTime()));
        if (b.hall() != null && !b.hall().isBlank()) {
            details.append(" \u00B7 ").append(b.hall());
        }
        details.append("\n");
        details.append("Seats: ").append(displayOrDash(b.seats())).append("\n");
        if (b.ticketTypes() != null && !b.ticketTypes().isBlank()) {
            details.append("Tickets: ").append(b.ticketTypes()).append("\n");
        }
        details.append("Snacks: ").append(displayOrDash(b.snacks())).append("\n\n");
        details.append("Payment Method: ").append(displayOrDash(b.paymentMethod())).append("\n");
        if (b.discount() > 0) {
            details.append("Discount: -").append(Pricing.money(b.discount())).append("\n");
        }
        if (b.paymentFee() > 0) {
            details.append("Payment Fee: ").append(Pricing.money(b.paymentFee())).append("\n");
        }
        details.append("Total Paid: ").append(Pricing.money(b.total())).append("\n");
        if (b.soldAt() != null && !b.soldAt().isBlank()) {
            details.append("Booked At: ").append(b.soldAt());
        }

        JOptionPane.showMessageDialog(this, details.toString(),
                "Booking Details \u2014 " + displayOrDash(b.code()),
                JOptionPane.INFORMATION_MESSAGE);
    }

    private void onBuyTickets() {
        new MovieSelectionScreen(currentUser).setVisible(true);
        dispose();
    }

    private void onBack() {
        new HomeScreen(currentUser).setVisible(true);
        dispose();
    }

    // =========================================================================
    // Table helpers
    // =========================================================================

    private static DefaultTableModel createModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
    }

    private static JTable createTable(DefaultTableModel m) {
        var t = new JTable(m);
        t.putClientProperty(FlatClientProperties.STYLE,
                "rowHeight: 36; showHorizontalLines: true; showVerticalLines: false; cellMargins: 2,12,2,12");
        t.setFillsViewportHeight(true);
        t.setAutoCreateRowSorter(true);
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.getTableHeader().setReorderingAllowed(false);
        t.getTableHeader().putClientProperty(FlatClientProperties.STYLE,
                "height: 36; font: bold; cellMargins: 2,12,2,12");
        return t;
    }

    private static void configureColumnWidths(TableColumnModel cols) {
        int[] widths = { 110, 240, 115, 90, 160, 220, 110, 140 };
        for (int i = 0; i < widths.length && i < cols.getColumnCount(); i++) {
            cols.getColumn(i).setPreferredWidth(widths[i]);
        }
    }

    private static String displayOrDash(String value) {
        return (value == null || value.isBlank()) ? "\u2014" : value.trim();
    }

    public static void main(String[] args) {
        Database.init();
        Theme.install();
        SwingUtilities.invokeLater(() -> new MyBookingsScreen().setVisible(true));
    }
}
