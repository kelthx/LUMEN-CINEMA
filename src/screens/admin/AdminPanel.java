package screens.admin;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.ui.FlatLineBorder;
import db.Database;
import model.Account;
import model.Booking;
import model.Movie;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Admin Panel: Queued, Schedule, Sales, Users. Requires FlatLaf
 * (com.formdev:flatlaf) and Java 17+.
 */
public class AdminPanel extends JFrame {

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
        c.putClientProperty(FlatClientProperties.STYLE, "margin: " + FIELD_PAD + ",12," + FIELD_PAD + ",12");
        return c;
    }
    // ------------------------------------------------------------------------

    static final String PESO = "\u20B1";
    static final String GREEN = "#4ADE80";
    static final String[] MONTHS = { "All", "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December" };

    private static final DateTimeFormatter TIME_INPUT = DateTimeFormatter.ofPattern("H:mm");
    private static final DateTimeFormatter TIME_OUT = DateTimeFormatter.ofPattern("HH:mm");

    // ---- Format -> Hall mapping ---------------------------------------------
    private static final String[] HALLS_REGULAR = { "Cinema 1", "Cinema 2", "Cinema 3", "Cinema 4" };
    private static final String[] HALLS_LSF = { "Cinema 5" };
    private static final String[] HALLS_DC = { "Director's Club 1 (Cinema 7)", "Director's Club 2 (Cinema 8)" };
    private static final String[] FORMATS = { "Regular", "Large Screen Format", "Director's Club" };

    // ---- Session & table backing data ---------------------------------------
    private final Account currentAdmin;
    private List<Movie> scheduleMovies = List.of();
    private List<Booking> queuedBookings = List.of();

    // ---- Table models -------------------------------------------------------
    private final DefaultTableModel queuedModel = model("Code", "Customer", "Movie", "Date", "Time", "Seats",
            "Total", "Queued At");
    private final DefaultTableModel scheduleModel = model("Movie", "Date", "Time", "Hall", "Format", "Price",
            "Seats Sold");
    private final DefaultTableModel salesModel = model("Code", "Movie", "Show Date", "Time", "Seats", "Types", "Snacks",
            "Discount", "Total", "Payment", "Payment Fee", "Sold At");
    private final DefaultTableModel usersModel = model("Serial No.", "First Name", "Last Name", "Email / Username");

    private JTable queuedTable;
    private JTable scheduleTable;

    // ---- Filters & dynamic labels -------------------------------------------
    private final JTextField userSearch = padded(new JTextField(24));
    private final JLabel usersFooter = muted("0 accounts \u00B7 0 admins \u00B7 0 users");
    private final JLabel queuedFooter = muted("0 queued bookings");

    private final JTextField salesCode = padded(new JTextField(10));
    private final JComboBox<String> dayBox = new JComboBox<>(days());
    private final JComboBox<String> monthBox = new JComboBox<>(MONTHS);
    private final JComboBox<String> yearBox = new JComboBox<>(years());
    private final JLabel salesResultsLabel = muted("0 results");
    private final JLabel salesRevenueLabel = new JLabel("Revenue: " + PESO + "0.00");
    private final JLabel salesTicketsLabel = new JLabel("Tickets: 0");
    private final JLabel salesDiscountsLabel = new JLabel("Discounts: -" + PESO + "0.00");

    private StatCardRefs todayStat;
    private StatCardRefs weekStat;
    private StatCardRefs monthStat;
    private StatCardRefs yearStat;

    // ---- Navigation ---------------------------------------------------------
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final List<JButton> navButtons = new ArrayList<>();

    public AdminPanel() {
        this(Database.getDefaultAccountByRole(Database.ROLE_ADMIN));
    }

    public AdminPanel(Account currentAdmin) {
        super("Lumen Cinema \u2014 Admin Panel");
        this.currentAdmin = currentAdmin;
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        content.add(queuedPage(), "Queued");
        content.add(schedulePage(), "Schedule");
        content.add(salesPage(), "Sales");
        content.add(usersPage(), "Users");

        var root = new JPanel(new BorderLayout());
        root.add(sidebar(), BorderLayout.WEST);
        root.add(content, BorderLayout.CENTER);
        setContentPane(root);

        setSize(1200, 720);
        setMinimumSize(new Dimension(1000, 600));
        setLocationRelativeTo(null);

        refreshAll();
        show("Users");
    }

    // ======================= Sidebar =======================================

    private JPanel sidebar() {
        var side = new JPanel(new BorderLayout());
        side.setBackground(UIManager.getColor("Panel.background").darker());
        side.setBorder(new EmptyBorder(24, 16, 16, 16));
        side.setPreferredSize(new Dimension(230, 0));

        var brand = new JLabel("LUMEN");
        brand.putClientProperty(FlatClientProperties.STYLE, "foreground: " + ACCENT + "; font: bold +8");
        var head = new JPanel(new GridLayout(0, 1, 0, 2));
        head.setOpaque(false);
        head.add(brand);
        head.add(muted("Admin Panel"));

        var nav = new JPanel(new GridLayout(0, 1, 0, 6));
        nav.setOpaque(false);
        for (var label : List.of("Queued", "Schedule", "Sales", "Users"))
            nav.add(navButton(label));

        var top = new JPanel(new BorderLayout(0, 28));
        top.setOpaque(false);
        top.add(head, BorderLayout.NORTH);
        top.add(nav, BorderLayout.CENTER);

        var logOut = new JButton("Log Out");
        logOut.putClientProperty(FlatClientProperties.BUTTON_TYPE, "borderless");
        logOut.setHorizontalAlignment(SwingConstants.LEFT);
        logOut.addActionListener(e -> onLogOut());

        String adminLabel = currentAdmin != null
                ? currentAdmin.identifier() + " \u00B7 " + currentAdmin.serialNo()
                : "Admin";

        var footer = new JPanel(new GridLayout(0, 1, 0, 4));
        footer.setOpaque(false);
        footer.add(muted(adminLabel));
        footer.add(logOut);

        side.add(top, BorderLayout.NORTH);
        side.add(footer, BorderLayout.SOUTH);
        return side;
    }

    private JButton navButton(String label) {
        var b = new JButton(label);
        b.setActionCommand(label);
        b.setHorizontalAlignment(SwingConstants.LEFT);
        b.setFocusable(false);
        b.addActionListener(e -> show(label));
        navButtons.add(b);
        return b;
    }

    private void show(String card) {
        cards.show(content, card);
        for (var b : navButtons) {
            boolean on = b.getActionCommand().equals(card);
            b.putClientProperty(FlatClientProperties.BUTTON_TYPE, on ? null : "borderless");
            b.putClientProperty(FlatClientProperties.STYLE, on
                    ? "background: " + ACCENT + "; foreground: #FFFFFF; borderWidth: 0; margin: 10,16,10,16"
                    : "margin: 10,16,10,16");
        }
        switch (card) {
            case "Queued" -> refreshQueued();
            case "Schedule" -> refreshSchedule();
            case "Sales" -> refreshSales();
            case "Users" -> refreshUsers();
            default -> {
            }
        }
    }

    // ======================= Pages =========================================

    private JPanel queuedPage() {
        queuedTable = createTable(queuedModel);
        var confirm = primary("Confirm Payment");
        confirm.addActionListener(e -> onUpdateQueuedBooking(Database.BOOKING_PAID));
        var cancel = padded(new JButton("Cancel Booking"));
        cancel.addActionListener(e -> onUpdateQueuedBooking(Database.BOOKING_CANCELLED));
        var refresh = padded(new JButton("Refresh"));
        refresh.addActionListener(e -> refreshQueued());

        return page("Queued",
                null,
                wrapTable(queuedTable),
                row(10, confirm, cancel, refresh, queuedFooter));
    }

    private JPanel schedulePage() {
        scheduleTable = createTable(scheduleModel);
        scheduleTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && scheduleTable.getSelectedRow() >= 0) {
                    onEditMovie();
                }
            }
        });

        var add = primary("+ Add Movie");
        add.addActionListener(e -> onAddShowtime());
        var edit = padded(new JButton("Edit"));
        edit.addActionListener(e -> onEditMovie());
        var delete = padded(new JButton("Delete"));
        delete.addActionListener(e -> onDeleteMovie());
        var refresh = padded(new JButton("Refresh"));
        refresh.addActionListener(e -> refreshSchedule());

        return page("Schedule", null, wrapTable(scheduleTable), row(10, add, edit, delete, refresh));
    }

    private JPanel salesPage() {
        todayStat = createStatCard("Today");
        weekStat = createStatCard("This Week");
        monthStat = createStatCard("This Month");
        yearStat = createStatCard("This Year");

        var stats = new JPanel(new GridLayout(1, 4, 12, 0));
        stats.add(todayStat.card());
        stats.add(weekStat.card());
        stats.add(monthStat.card());
        stats.add(yearStat.card());

        salesCode.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Transaction code");
        onTextChange(salesCode, this::refreshSales);
        dayBox.addActionListener(e -> refreshSales());
        monthBox.addActionListener(e -> refreshSales());
        yearBox.addActionListener(e -> refreshSales());

        var clear = padded(new JButton("Clear"));
        clear.addActionListener(e -> {
            salesCode.setText("");
            dayBox.setSelectedIndex(0);
            monthBox.setSelectedIndex(0);
            yearBox.setSelectedIndex(0);
            refreshSales();
        });
        var refresh = padded(new JButton("Refresh"));
        refresh.addActionListener(e -> refreshSales());

        var filters = row(8,
                muted("Code:"), salesCode,
                muted("Day:"), dayBox,
                muted("Month:"), monthBox,
                muted("Year:"), yearBox,
                clear, refresh);

        var toolbar = new JPanel(new BorderLayout(0, 16));
        toolbar.add(stats, BorderLayout.NORTH);
        toolbar.add(filters, BorderLayout.CENTER);

        salesRevenueLabel.putClientProperty(FlatClientProperties.STYLE, "foreground: " + ACCENT + "; font: bold");
        salesDiscountsLabel.putClientProperty(FlatClientProperties.STYLE, "foreground: " + GREEN);

        return page("Sales History", toolbar, wrapTable(createTable(salesModel)),
                row(20, salesResultsLabel, salesRevenueLabel, salesTicketsLabel, salesDiscountsLabel));
    }

    private JPanel usersPage() {
        userSearch.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Search by name, email, or serial");
        onTextChange(userSearch, this::refreshUsers);
        userSearch.addActionListener(e -> refreshUsers());

        var clear = padded(new JButton("Clear"));
        clear.addActionListener(e -> {
            userSearch.setText("");
            refreshUsers();
        });
        var refresh = padded(new JButton("Refresh"));
        refresh.addActionListener(e -> refreshUsers());

        return page("User Accounts",
                row(8, muted("Search:"), userSearch, clear, refresh),
                wrapTable(createTable(usersModel)),
                row(0, usersFooter));
    }


    private StatCardRefs createStatCard(String period) {
        var label = muted(period.toUpperCase());
        label.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground; font: bold -1");
        var tickets = new JLabel("0");
        tickets.putClientProperty(FlatClientProperties.STYLE, "font: bold +8");
        var revenue = new JLabel(PESO + "0.00");
        revenue.putClientProperty(FlatClientProperties.STYLE, "foreground: " + ACCENT + "; font: bold +2");
        var discount = new JLabel("-" + PESO + "0.00");
        discount.putClientProperty(FlatClientProperties.STYLE, "foreground: " + GREEN + "; font: bold");

        var card = new JPanel(new GridLayout(0, 1, 0, 2));
        card.setBorder(new FlatLineBorder(new Insets(14, 16, 14, 16),
                UIManager.getColor("Component.borderColor"), 1, ARC));
        card.add(label);
        card.add(tickets);
        card.add(muted("tickets sold"));
        card.add(revenue);
        card.add(discount);
        card.add(muted("discounts given"));
        return new StatCardRefs(card, tickets, revenue, discount);
    }

    private record StatCardRefs(JPanel card, JLabel tickets, JLabel revenue, JLabel discount) {
    }

    // ======================= Database Refreshers ===========================

    private void refreshAll() {
        refreshQueued();
        refreshSchedule();
        refreshSales();
        refreshUsers();
    }

    private void refreshQueued() {
        queuedBookings = Database.getBookings(Database.BOOKING_QUEUED, null, null, null, null);
        queuedModel.setRowCount(0);
        for (Booking b : queuedBookings) {
            queuedModel.addRow(new Object[] {
                    b.code(),
                    b.customerName() + " (" + b.accountSerial() + ")",
                    b.movieTitle(),
                    b.showDate(),
                    b.showTime(),
                    b.seats(),
                    String.format("%s%.2f", PESO, b.total()),
                    b.soldAt()
            });
        }
        int n = queuedBookings.size();
        queuedFooter.setText(n + (n == 1 ? " queued booking" : " queued bookings"));
    }

    private void refreshSchedule() {
        scheduleMovies = Database.getAllMovies();
        scheduleModel.setRowCount(0);
        for (Movie m : scheduleMovies) {
            String dateText = m.comingSoon() ? "Coming Soon" : m.showDate();
            String timeText = m.comingSoon() ? "\u2014" : m.showTime();
            String priceText = (m.comingSoon() && m.price() <= 0)
                    ? "TBA"
                    : String.format("%s%.2f", PESO, m.price());
            scheduleModel.addRow(new Object[] {
                    m.title(),
                    dateText,
                    timeText,
                    m.hall(),
                    m.format(),
                    priceText,
                    m.seatsSold()
            });
        }
    }

    private void refreshSales() {
        Database.SalesSummary summary = Database.getSalesSummary();
        applyPeriodStats(todayStat, summary.today());
        applyPeriodStats(weekStat, summary.week());
        applyPeriodStats(monthStat, summary.month());
        applyPeriodStats(yearStat, summary.year());

        Integer day = dayBox.getSelectedIndex() == 0 ? null : dayBox.getSelectedIndex();
        Integer month = monthBox.getSelectedIndex() == 0 ? null : monthBox.getSelectedIndex();
        Integer year = yearBox.getSelectedIndex() == 0 ? null
                : Integer.parseInt((String) yearBox.getSelectedItem());

        List<Booking> sales = Database.getBookings(Database.BOOKING_PAID, salesCode.getText(), day, month, year);
        salesModel.setRowCount(0);

        double totalRevenue = 0;
        double totalDiscounts = 0;
        int totalTickets = 0;

        for (Booking b : sales) {
            salesModel.addRow(new Object[] {
                    b.code(),
                    b.movieTitle(),
                    b.showDate(),
                    b.showTime(),
                    b.seats(),
                    b.ticketTypes(),
                    b.snacks(),
                    String.format("-%s%.2f", PESO, b.discount()),
                    String.format("%s%.2f", PESO, b.total()),
                    b.paymentMethod(),
                    String.format("%s%.2f", PESO, b.paymentFee()),
                    b.soldAt()
            });
            totalRevenue += b.total();
            totalDiscounts += b.discount();
            totalTickets += b.seatCount();
        }

        int n = sales.size();
        salesResultsLabel.setText(n + (n == 1 ? " result" : " results"));
        salesRevenueLabel.setText(String.format("Revenue: %s%.2f", PESO, totalRevenue));
        salesTicketsLabel.setText("Tickets: " + totalTickets);
        salesDiscountsLabel.setText(String.format("Discounts: -%s%.2f", PESO, totalDiscounts));
    }

    private void applyPeriodStats(StatCardRefs refs, Database.PeriodStats stats) {
        refs.tickets().setText(String.valueOf(stats.tickets()));
        refs.revenue().setText(String.format("%s%.2f", PESO, stats.revenue()));
        refs.discount().setText(String.format("-%s%.2f", PESO, stats.discounts()));
    }

    private void refreshUsers() {
        List<Account> accounts = Database.getAccounts(userSearch.getText());
        usersModel.setRowCount(0);
        for (Account a : accounts) {
            usersModel.addRow(new Object[] {
                    a.serialNo(),
                    a.firstName(),
                    a.lastName(),
                    a.identifier()
            });
        }
        int[] counts = Database.getAccountCounts();
        usersFooter.setText(String.format("%d %s \u00B7 %d %s \u00B7 %d %s",
                counts[0], counts[0] == 1 ? "account" : "accounts",
                counts[1], counts[1] == 1 ? "admin" : "admins",
                counts[2], counts[2] == 1 ? "user" : "users"));
    }

    // ======================= Dialogs & actions =============================

    private void onAddShowtime() {
        showMovieDialog(null);
    }

    private void onEditMovie() {
        Movie selected = selectedScheduleMovie();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Select a movie row first.", "Edit Movie",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        showMovieDialog(selected);
    }

    private void onDeleteMovie() {
        Movie selected = selectedScheduleMovie();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Select a movie row first.", "Delete Movie",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(
                this,
                "Delete \"" + selected.title() + "\" from the schedule?",
                "Confirm Delete",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (confirm == JOptionPane.YES_OPTION) {
            Database.deleteMovie(selected.id());
            refreshSchedule();
        }
    }

    private Movie selectedScheduleMovie() {
        int viewRow = scheduleTable.getSelectedRow();
        if (viewRow < 0)
            return null;
        int modelRow = scheduleTable.convertRowIndexToModel(viewRow);
        return (modelRow >= 0 && modelRow < scheduleMovies.size()) ? scheduleMovies.get(modelRow) : null;
    }

    private void onUpdateQueuedBooking(String newStatus) {
        int viewRow = queuedTable.getSelectedRow();
        if (viewRow < 0) {
            JOptionPane.showMessageDialog(this, "Select a queued booking first.", "Queued Bookings",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int modelRow = queuedTable.convertRowIndexToModel(viewRow);
        Booking b = queuedBookings.get(modelRow);
        Database.updateBookingStatus(b.id(), newStatus);
        refreshQueued();
        refreshSales();
    }

    private void showMovieDialog(Movie existing) {
        boolean editing = existing != null;
        final File[] posterFile = {
                (editing && !existing.posterPath().isBlank()) ? new File(existing.posterPath()) : null
        };

        // ---- Poster thumbnail + pick button ---
        var posterThumb = new JLabel(
                posterFile[0] != null ? posterFile[0].getName() : "No image selected"
        );
        posterThumb.putClientProperty(FlatClientProperties.STYLE, posterFile[0] != null
                ? "foreground: #FFFFFF; font: plain"
                : "foreground: $Label.disabledForeground; font: italic");
        posterThumb.setHorizontalAlignment(SwingConstants.CENTER);
        posterThumb.setPreferredSize(new Dimension(340, 28));

        var posterBtn = new JButton("Choose Poster\u2026");
        posterBtn.putClientProperty(FlatClientProperties.STYLE,
                "margin: " + FIELD_PAD + ",12," + FIELD_PAD + ",12");
        posterBtn.addActionListener(e -> {
            File initialDir = new File("src" + File.separator + "assets" + File.separator + "posters");
            if (!initialDir.exists()) initialDir.mkdirs();
            var chooser = new JFileChooser(initialDir);
            chooser.setDialogTitle("Select a movie poster");
            chooser.setFileFilter(new FileNameExtensionFilter(
                    "Images (*.jpg, *.jpeg, *.png, *.gif, *.webp)",
                    "jpg", "jpeg", "png", "gif", "webp"));
            chooser.setAcceptAllFileFilterUsed(false);
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                posterFile[0] = chooser.getSelectedFile();
                posterThumb.setText(posterFile[0].getName());
                posterThumb.putClientProperty(FlatClientProperties.STYLE,
                        "foreground: #FFFFFF; font: plain");
            }
        });

        // ---- Fields ---
        var movieTitle = padded(new JTextField());
        movieTitle.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Movie title");

        var description = new JTextArea(3, 20);
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        description.putClientProperty(FlatClientProperties.STYLE,
                "arc: " + ARC + "; margin: " + FIELD_PAD + ",12," + FIELD_PAD + ",12");
        var descScroll = new JScrollPane(description);
        descScroll.setBorder(BorderFactory.createLineBorder(
                UIManager.getColor("Component.borderColor")));
        descScroll.putClientProperty(FlatClientProperties.STYLE, "arc: " + ARC);

        var format = new JComboBox<>(FORMATS);
        var hall = new JComboBox<>(HALLS_REGULAR);

        format.addActionListener(e -> {
            hall.removeAllItems();
            String[] options = switch (format.getSelectedIndex()) {
                case 1 -> HALLS_LSF;
                case 2 -> HALLS_DC;
                default -> HALLS_REGULAR;
            };
            for (var h : options) hall.addItem(h);
        });

        var date = padded(new JTextField());
        date.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT,
                "YYYY-MM-DD  (optional \u2014 leave blank for Coming Soon)");

        var time = padded(new JTextField());
        time.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "HH:mm  (optional)");

        var price = padded(new JTextField());
        price.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "0.00");

        if (editing) {
            movieTitle.setText(existing.title());
            description.setText(existing.description());
            format.setSelectedItem(existing.format());
            hall.setSelectedItem(existing.hall());
            date.setText(existing.showDate());
            time.setText(existing.showTime());
            if (existing.price() > 0) {
                price.setText(String.format("%.2f", existing.price()));
            }
        }

        // ---- Layout ---
        var form = new JPanel(new GridBagLayout());
        var g = new GridBagConstraints();
        g.gridx = 0;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.anchor = GridBagConstraints.WEST;

        addRow(form, g, muted("Poster"), 0);
        addRow(form, g, posterBtn, 6);
        addRow(form, g, posterThumb, 4);

        addRow(form, g, muted("Movie Title"), 12);
        addRow(form, g, movieTitle, 6);

        addRow(form, g, muted("Description"), 12);
        addRow(form, g, descScroll, 6);

        addRow(form, g, pair(muted("Format"), muted("Hall")), 12);
        addRow(form, g, pair(format, hall), 6);

        addRow(form, g, muted("Show Date"), 12);
        addRow(form, g, date, 6);

        addRow(form, g, muted("Show Time"), 10);
        addRow(form, g, time, 6);

        addRow(form, g, muted("Price (" + PESO + ")"), 12);
        addRow(form, g, price, 6);

        form.setPreferredSize(new Dimension(380, form.getPreferredSize().height));

        String dialogTitle = editing ? "Edit Movie" : "Add Movie";
        String submitLabel = editing ? "Save Changes" : "Add Movie";

        while (true) {
            int choice = JOptionPane.showOptionDialog(this, form, dialogTitle,
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null,
                    new String[]{submitLabel, "Cancel"}, submitLabel);
            if (choice != 0) return;

            String titleText = movieTitle.getText().trim();
            if (titleText.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Movie title is required.", dialogTitle,
                        JOptionPane.WARNING_MESSAGE);
                continue;
            }

            String dateText = date.getText().trim();
            String timeText = time.getText().trim();
            boolean hasDate = !dateText.isEmpty();
            boolean hasTime = !timeText.isEmpty();
            if (hasDate != hasTime) {
                JOptionPane.showMessageDialog(this,
                        "Provide both Show Date and Show Time, or leave both blank for Coming Soon.",
                        dialogTitle, JOptionPane.WARNING_MESSAGE);
                continue;
            }

            boolean isComingSoon = !hasDate;
            String normalizedTime = "";
            if (!isComingSoon) {
                try {
                    LocalDate.parse(dateText);
                } catch (DateTimeParseException ex) {
                    JOptionPane.showMessageDialog(this, "Show Date must be in YYYY-MM-DD format.",
                            dialogTitle, JOptionPane.WARNING_MESSAGE);
                    continue;
                }
                try {
                    normalizedTime = LocalTime.parse(timeText, TIME_INPUT).format(TIME_OUT);
                } catch (DateTimeParseException ex) {
                    JOptionPane.showMessageDialog(this, "Show Time must be in HH:mm format (e.g. 14:30).",
                            dialogTitle, JOptionPane.WARNING_MESSAGE);
                    continue;
                }
            }

            double parsedPrice = 0;
            String priceText = price.getText().trim();
            if (!priceText.isEmpty()) {
                try {
                    parsedPrice = Double.parseDouble(priceText);
                    if (parsedPrice < 0) throw new NumberFormatException();
                } catch (NumberFormatException ex) {
                    JOptionPane.showMessageDialog(this, "Enter a valid non-negative price.",
                            dialogTitle, JOptionPane.WARNING_MESSAGE);
                    continue;
                }
            } else if (!isComingSoon) {
                JOptionPane.showMessageDialog(this, "Enter a ticket price for a scheduled movie.",
                        dialogTitle, JOptionPane.WARNING_MESSAGE);
                continue;
            }

            String posterPath = storePosterFile(posterFile[0]);
            String selectedFormat = (String) format.getSelectedItem();
            String selectedHall = (String) hall.getSelectedItem();

            if (editing) {
                Database.updateMovie(existing.id(), titleText, description.getText(), posterPath,
                        selectedFormat, selectedHall, dateText, normalizedTime, parsedPrice, isComingSoon);
            } else {
                Database.addMovie(titleText, description.getText(), posterPath,
                        selectedFormat, selectedHall, dateText, normalizedTime, parsedPrice, isComingSoon);
            }
            refreshSchedule();
            return;
        }
    }

    private static String storePosterFile(File selected) {
        if (selected == null)
            return "";
        Path postersDir = Path.of("src", "assets", "posters").toAbsolutePath().normalize();
        Path source = selected.toPath().toAbsolutePath().normalize();

        if (source.startsWith(postersDir)) {
            return "src/assets/posters/" + postersDir.relativize(source).toString().replace('\\', '/');
        }

        try {
            Files.createDirectories(postersDir);
            String fileName = selected.getName();
            Path target = postersDir.resolve(fileName);
            if (Files.exists(target)) {
                String stem = fileName;
                String ext = "";
                int dot = fileName.lastIndexOf('.');
                if (dot > 0) {
                    stem = fileName.substring(0, dot);
                    ext = fileName.substring(dot);
                }
                target = postersDir.resolve(stem + "_" + System.currentTimeMillis() + ext);
            }
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
            return "src/assets/posters/" + target.getFileName();
        } catch (IOException e) {
            return selected.getAbsolutePath();
        }
    }

    private void onLogOut() {
        new AdminLoginScreen().setVisible(true);
        dispose();
    }

    // ======================= Layout helpers ================================

    /** Standard page: heading, optional toolbar, body (table), optional footer. */
    private static JPanel page(String heading, JComponent toolbar, JComponent body, JComponent footer) {
        var top = new JPanel(new BorderLayout(0, 16));
        top.setBorder(new EmptyBorder(24, 24, 0, 24));
        top.add(title(heading), BorderLayout.NORTH);
        if (toolbar != null)
            top.add(toolbar, BorderLayout.CENTER);

        var middle = new JPanel(new BorderLayout());
        middle.setBorder(new EmptyBorder(0, 24, 0, 24));
        middle.add(body);

        var p = new JPanel(new BorderLayout(0, 14));
        p.add(top, BorderLayout.NORTH);
        p.add(middle, BorderLayout.CENTER);
        if (footer != null) {
            footer.setBorder(new EmptyBorder(0, 24, 16, 24));
            p.add(footer, BorderLayout.SOUTH);
        }
        return p;
    }

    /** Horizontal row with fixed gaps, left-aligned. */
    private static JPanel row(int gap, JComponent... items) {
        var p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.X_AXIS));
        for (int i = 0; i < items.length; i++) {
            if (i > 0)
                p.add(Box.createHorizontalStrut(gap));
            items[i].setMaximumSize(items[i].getPreferredSize());
            items[i].setAlignmentY(Component.CENTER_ALIGNMENT);
            p.add(items[i]);
        }
        p.add(Box.createHorizontalGlue());
        return p;
    }

    private static JPanel pair(JComponent a, JComponent b) {
        var p = new JPanel(new GridLayout(1, 2, 12, 0));
        p.add(a);
        p.add(b);
        return p;
    }

    private static void addRow(JPanel p, GridBagConstraints g, JComponent c, int topGap) {
        g.insets = new Insets(topGap, 0, 0, 0);
        p.add(c, g);
    }

    private static void onTextChange(JTextField field, Runnable action) {
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                action.run();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                action.run();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                action.run();
            }
        });
    }

    private static JButton primary(String text) {
        var b = new JButton(text);
        b.putClientProperty(FlatClientProperties.STYLE,
                "background: " + ACCENT + "; foreground: #FFFFFF; margin: " + FIELD_PAD + ",16," + FIELD_PAD + ",16");
        return b;
    }

    private static DefaultTableModel model(String... columns) {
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

    private static JScrollPane wrapTable(JTable t) {
        var scroll = new JScrollPane(t);
        scroll.setBorder(BorderFactory.createLineBorder(UIManager.getColor("Component.borderColor")));
        return scroll;
    }

    private static String[] days() {
        var d = new String[32];
        d[0] = "All";
        for (int i = 1; i <= 31; i++)
            d[i] = String.valueOf(i);
        return d;
    }

    private static String[] years() {
        int now = Year.now().getValue();
        var y = new String[6];
        y[0] = "All";
        for (int i = 1; i < y.length; i++)
            y[i] = String.valueOf(now - (i - 1));
        return y;
    }

    public static void main(String[] args) {
        Database.init();
        installTheme();
        SwingUtilities.invokeLater(() -> new AdminPanel().setVisible(true));
    }
}
