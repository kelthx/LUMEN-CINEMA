package screens.admin;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatLineBorder;
import db.Database;
import db.MovieCatalog;
import model.Account;
import model.Booking;
import model.CatalogMovie;
import model.Movie;
import utils.Posters;
import utils.Pricing;
import utils.Theme;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.QuadCurve2D;
import java.io.File;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Admin Panel: Movies, Queued, Schedule, Sales, Users. Requires FlatLaf
 * (com.formdev:flatlaf) and Java 17+.
 */
public class AdminPanel extends JFrame {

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
    private List<CatalogMovie> catalogMovies = List.of();
    private List<Movie> queuedMovies = List.of();
    private List<Movie> scheduleMovies = List.of();

    // ---- Table models -------------------------------------------------------
    private final DefaultTableModel catalogModel = model("Movie", "Description", "Poster", "Schedules");
    private final DefaultTableModel queuedModel = model("Movie", "Status", "Show Date", "Show Time",
            "Open At", "Hall", "Format", "Price", "Blocked Seats");
    private final DefaultTableModel scheduleModel = model("Movie", "Status", "Date", "Time", "Hall", "Format", "Price",
            "Seats Sold");
    private final DefaultTableModel salesModel = model("Code", "Movie", "Show Date", "Time", "Seats", "Types", "Snacks",
            "Discount", "Total", "Payment", "Payment Fee", "Sold At");
    private final DefaultTableModel usersModel = model("Serial No.", "First Name", "Last Name", "Email / Username");

    private JTable catalogTable;
    private JTable queuedTable;
    private JTable scheduleTable;

    // ---- Filters & dynamic labels -------------------------------------------
    private final JTextField userSearch = Theme.padded(new JTextField(24));
    private final JLabel usersFooter = Theme.muted("0 accounts \u00B7 0 admins \u00B7 0 users");
    private final JLabel queuedFooter = Theme.muted("0 schedules");

    private final JTextField salesCode = Theme.padded(new JTextField(10));
    private final JComboBox<String> dayBox = new JComboBox<>(days());
    private final JComboBox<String> monthBox = new JComboBox<>(MONTHS);
    private final JComboBox<String> yearBox = new JComboBox<>(years());
    private final JLabel salesResultsLabel = Theme.muted("0 results");
    private final JLabel salesRevenueLabel = new JLabel("Revenue: " + Pricing.money(0));
    private final JLabel salesTicketsLabel = new JLabel("Tickets: 0");
    private final JLabel salesDiscountsLabel = new JLabel("Discounts: -" + Pricing.money(0));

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

        content.add(catalogPage(), "Movies");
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
        Theme.fullscreen(this);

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
        brand.putClientProperty(FlatClientProperties.STYLE, "foreground: " + Theme.ACCENT + "; font: bold +8");
        var head = new JPanel(new GridLayout(0, 1, 0, 2));
        head.setOpaque(false);
        head.add(brand);
        head.add(Theme.muted("Admin Panel"));

        var nav = new JPanel(new GridLayout(0, 1, 0, 6));
        nav.setOpaque(false);
        for (var label : List.of("Movies", "Queued", "Schedule", "Sales", "Users"))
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
        footer.add(Theme.muted(adminLabel));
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
                    ? "background: " + Theme.ACCENT + "; foreground: #FFFFFF; borderWidth: 0; margin: 10,16,10,16"
                    : "margin: 10,16,10,16");
        }
        switch (card) {
            case "Movies" -> refreshCatalog();
            case "Queued" -> refreshQueued();
            case "Schedule" -> refreshSchedule();
            case "Sales" -> refreshSales();
            case "Users" -> refreshUsers();
            default -> {
            }
        }
    }

    // ======================= Pages =========================================

    private JPanel catalogPage() {
        catalogTable = createTable(catalogModel);
        catalogTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && catalogTable.getSelectedRow() >= 0) {
                    onEditMovie();
                }
            }
        });

        var register = Theme.primary("+ Register Movie");
        register.addActionListener(e -> showMovieDialog(null));
        var edit = Theme.padded(new JButton("Edit Movie"));
        edit.addActionListener(e -> onEditMovie());
        var delete = Theme.padded(new JButton("Delete Movie"));
        delete.addActionListener(e -> onDeleteMovie());
        var refresh = Theme.padded(new JButton("Refresh"));
        refresh.addActionListener(e -> refreshCatalog());

        return page("Movies", null, wrapTable(catalogTable), row(10, register, edit, delete, refresh));
    }

    private JPanel queuedPage() {
        queuedTable = createTable(queuedModel);
        queuedTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && queuedTable.getSelectedRow() >= 0) {
                    onEditSchedule();
                }
            }
        });

        var edit = Theme.primary("Edit Schedule");
        edit.addActionListener(e -> onEditSchedule());
        var refresh = Theme.padded(new JButton("Refresh"));
        refresh.addActionListener(e -> refreshQueued());

        return page("Queued",
                null,
                wrapTable(queuedTable),
                row(10, edit, refresh, queuedFooter));
    }

    private JPanel schedulePage() {
        scheduleTable = createTable(scheduleModel);

        var add = Theme.primary("+ Add Schedule");
        add.addActionListener(e -> showScheduleDialog(null));
        var delete = Theme.padded(new JButton("Delete Schedule"));
        delete.addActionListener(e -> onDeleteSchedule());
        var refresh = Theme.padded(new JButton("Refresh"));
        refresh.addActionListener(e -> refreshSchedule());

        return page("Schedule", null, wrapTable(scheduleTable), row(10, add, delete, refresh));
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

        var clear = Theme.padded(new JButton("Clear"));
        clear.addActionListener(e -> {
            salesCode.setText("");
            dayBox.setSelectedIndex(0);
            monthBox.setSelectedIndex(0);
            yearBox.setSelectedIndex(0);
            refreshSales();
        });
        var refresh = Theme.padded(new JButton("Refresh"));
        refresh.addActionListener(e -> refreshSales());

        var filters = row(8,
                Theme.muted("Code:"), salesCode,
                Theme.muted("Day:"), dayBox,
                Theme.muted("Month:"), monthBox,
                Theme.muted("Year:"), yearBox,
                clear, refresh);

        var toolbar = new JPanel(new BorderLayout(0, 16));
        toolbar.add(stats, BorderLayout.NORTH);
        toolbar.add(filters, BorderLayout.CENTER);

        salesRevenueLabel.putClientProperty(FlatClientProperties.STYLE, "foreground: " + Theme.ACCENT + "; font: bold");
        salesDiscountsLabel.putClientProperty(FlatClientProperties.STYLE, "foreground: " + Theme.SUCCESS);

        return page("Sales History", toolbar, wrapTable(createTable(salesModel)),
                row(20, salesResultsLabel, salesRevenueLabel, salesTicketsLabel, salesDiscountsLabel));
    }

    private JPanel usersPage() {
        userSearch.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Search by name, email, or serial");
        onTextChange(userSearch, this::refreshUsers);
        userSearch.addActionListener(e -> refreshUsers());

        var clear = Theme.padded(new JButton("Clear"));
        clear.addActionListener(e -> {
            userSearch.setText("");
            refreshUsers();
        });
        var refresh = Theme.padded(new JButton("Refresh"));
        refresh.addActionListener(e -> refreshUsers());

        return page("User Accounts",
                row(8, Theme.muted("Search:"), userSearch, clear, refresh),
                wrapTable(createTable(usersModel)),
                row(0, usersFooter));
    }


    private StatCardRefs createStatCard(String period) {
        var label = Theme.muted(period.toUpperCase());
        label.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground; font: bold -1");
        var tickets = new JLabel("0");
        tickets.putClientProperty(FlatClientProperties.STYLE, "font: bold +8");
        var revenue = new JLabel(Pricing.money(0));
        revenue.putClientProperty(FlatClientProperties.STYLE, "foreground: " + Theme.ACCENT + "; font: bold +2");
        var discount = new JLabel("-" + Pricing.money(0));
        discount.putClientProperty(FlatClientProperties.STYLE, "foreground: " + Theme.SUCCESS + "; font: bold");

        var card = new JPanel(new GridLayout(0, 1, 0, 2));
        card.setBorder(new FlatLineBorder(new Insets(14, 16, 14, 16),
                UIManager.getColor("Component.borderColor"), 1, Theme.ARC));
        card.add(label);
        card.add(tickets);
        card.add(Theme.muted("tickets sold"));
        card.add(revenue);
        card.add(discount);
        card.add(Theme.muted("discounts given"));
        return new StatCardRefs(card, tickets, revenue, discount);
    }

    private record StatCardRefs(JPanel card, JLabel tickets, JLabel revenue, JLabel discount) {
    }

    // ======================= Database Refreshers ===========================

    private void refreshAll() {
        refreshCatalog();
        refreshQueued();
        refreshSchedule();
        refreshSales();
        refreshUsers();
    }

    private void refreshCatalog() {
        catalogMovies = MovieCatalog.getAll();
        catalogModel.setRowCount(0);
        for (CatalogMovie m : catalogMovies) {
            String poster = m.posterPath().isBlank() ? "\u2014" : new File(m.posterPath()).getName();
            catalogModel.addRow(new Object[] {
                    m.title(),
                    m.description(),
                    poster,
                    m.scheduleCount()
            });
        }
    }

    private void refreshQueued() {
        List<Movie> all = new ArrayList<>(Database.getAllMovies());
        all.sort(Comparator.comparing((Movie m) -> !Database.isMovieComingSoon(m)));
        queuedMovies = all;
        queuedModel.setRowCount(0);

        int comingSoonOrScheduled = 0;
        int liveCount = 0;

        for (Movie m : queuedMovies) {
            boolean comingSoon = Database.isMovieComingSoon(m);
            if (comingSoon) comingSoonOrScheduled++;
            else liveCount++;

            String statusText = Database.releaseStatusLabel(m);
            String showDateText = m.showDate().isBlank() ? "\u2014" : m.showDate();
            String showTimeText = m.showTime().isBlank() ? "\u2014" : m.showTime();
            String openAtText = (!m.openDate().isBlank() || !m.openTime().isBlank())
                    ? (m.openDate() + " " + m.openTime()).trim()
                    : (m.comingSoon() ? "\u2014" : "Immediate");
            String priceText = m.price() <= 0
                    ? "TBA"
                    : Pricing.money(m.price());
            Set<String> blocked = Database.parseSeatCodes(m.blockedSeats());
            String blockedText = blocked.isEmpty()
                    ? "None"
                    : blocked.size() + " (" + m.blockedSeats() + ")";

            queuedModel.addRow(new Object[] {
                    m.title(),
                    statusText,
                    showDateText,
                    showTimeText,
                    openAtText,
                    m.hall(),
                    m.format(),
                    priceText,
                    blockedText
            });
        }

        queuedFooter.setText(String.format("%d %s \u00B7 %d queued / coming soon \u00B7 %d live",
                queuedMovies.size(), queuedMovies.size() == 1 ? "schedule" : "schedules",
                comingSoonOrScheduled, liveCount));
    }

    private void refreshSchedule() {
        scheduleMovies = Database.getAllMovies();
        scheduleModel.setRowCount(0);
        for (Movie m : scheduleMovies) {
            boolean noShowtime = m.comingSoon() || m.showDate().isBlank() || m.showTime().isBlank();
            String statusText = Database.releaseStatusLabel(m);
            String dateText = noShowtime ? "Coming Soon" : m.showDate();
            String timeText = noShowtime ? "\u2014" : m.showTime();
            String priceText = (noShowtime && m.price() <= 0)
                    ? "TBA"
                    : Pricing.money(m.price());
            scheduleModel.addRow(new Object[] {
                    m.title(),
                    statusText,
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
                    "-" + Pricing.money(Math.abs(b.discount())),
                    Pricing.money(b.total()),
                    b.paymentMethod(),
                    Pricing.money(b.paymentFee()),
                    b.soldAt()
            });
            totalRevenue += b.total();
            totalDiscounts += b.discount();
            totalTickets += b.seatCount();
        }

        int n = sales.size();
        salesResultsLabel.setText(n + (n == 1 ? " result" : " results"));
        salesRevenueLabel.setText("Revenue: " + Pricing.money(totalRevenue));
        salesTicketsLabel.setText("Tickets: " + totalTickets);
        salesDiscountsLabel.setText("Discounts: -" + Pricing.money(Math.abs(totalDiscounts)));
    }

    private void applyPeriodStats(StatCardRefs refs, Database.PeriodStats stats) {
        refs.tickets().setText(String.valueOf(stats.tickets()));
        refs.revenue().setText(Pricing.money(stats.revenue()));
        refs.discount().setText("-" + Pricing.money(Math.abs(stats.discounts())));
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

    private void onEditMovie() {
        CatalogMovie selected = selectedRow(catalogTable, catalogMovies);
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Select a movie row first.", "Edit Movie",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        showMovieDialog(selected);
    }

    private void onDeleteMovie() {
        CatalogMovie selected = selectedRow(catalogTable, catalogMovies);
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Select a movie row first.", "Delete Movie",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(
                this,
                "Delete \"" + selected.title() + "\" from the system?",
                "Confirm Delete",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) return;

        if (!MovieCatalog.delete(selected.id())) {
            JOptionPane.showMessageDialog(this, "This movie still has schedules. Delete those first.",
                    "Delete Movie", JOptionPane.WARNING_MESSAGE);
        }
        refreshCatalog();
    }

    private void onEditSchedule() {
        Movie selected = selectedRow(queuedTable, queuedMovies);
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Select a schedule row first.", "Edit Schedule",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        showScheduleDialog(selected);
    }

    private void onDeleteSchedule() {
        Movie selected = selectedRow(scheduleTable, scheduleMovies);
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Select a schedule row first.", "Delete Schedule",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(
                this,
                "Delete this schedule of \"" + selected.title() + "\"?\nIts bookings will also be removed.",
                "Confirm Delete",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (confirm == JOptionPane.YES_OPTION) {
            Database.deleteMovie(selected.id());
            refreshCatalog();
            refreshQueued();
            refreshSchedule();
        }
    }

    private static <T> T selectedRow(JTable table, List<T> items) {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0)
            return null;
        int modelRow = table.convertRowIndexToModel(viewRow);
        return (modelRow >= 0 && modelRow < items.size()) ? items.get(modelRow) : null;
    }

    /** Register or edit a movie: poster, title and description only. */
    private void showMovieDialog(CatalogMovie existing) {
        boolean editing = existing != null;
        final File[] posterFile = {
                (editing && !existing.posterPath().isBlank()) ? new File(existing.posterPath()) : null
        };

        // ---- Poster thumbnail + pick button ---
        var posterThumb = new JLabel(
                posterFile[0] != null ? posterFile[0].getName() : "No image selected"
        );
        posterThumb.putClientProperty(FlatClientProperties.STYLE, posterFile[0] != null
                ? "foreground: " + Theme.TEXT + "; font: plain"
                : "foreground: $Label.disabledForeground; font: italic");
        posterThumb.setHorizontalAlignment(SwingConstants.CENTER);
        posterThumb.setPreferredSize(new Dimension(340, 28));

        var posterBtn = Theme.padded(new JButton("Choose Poster\u2026"));
        posterBtn.addActionListener(e -> {
            File initialDir = Posters.DIR.toFile();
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
                        "foreground: " + Theme.TEXT + "; font: plain");
            }
        });

        // ---- Fields ---
        var movieTitle = Theme.padded(new JTextField());
        movieTitle.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Movie title");

        var description = new JTextArea(3, 20);
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        description.putClientProperty(FlatClientProperties.STYLE,
                "arc: " + Theme.ARC + "; margin: " + Theme.FIELD_PAD + ",12," + Theme.FIELD_PAD + ",12");
        var descScroll = new JScrollPane(description);
        descScroll.setBorder(BorderFactory.createLineBorder(
                UIManager.getColor("Component.borderColor")));
        descScroll.putClientProperty(FlatClientProperties.STYLE, "arc: " + Theme.ARC);

        if (editing) {
            movieTitle.setText(existing.title());
            description.setText(existing.description());
        }

        // ---- Layout ---
        var form = new JPanel(new GridBagLayout());
        var g = new GridBagConstraints();
        g.gridx = 0;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.anchor = GridBagConstraints.WEST;

        addRow(form, g, Theme.muted("Poster"), 0);
        addRow(form, g, posterBtn, 6);
        addRow(form, g, posterThumb, 4);
        addRow(form, g, Theme.muted("Movie Title"), 12);
        addRow(form, g, movieTitle, 6);
        addRow(form, g, Theme.muted("Description"), 12);
        addRow(form, g, descScroll, 6);
        form.setPreferredSize(new Dimension(400, form.getPreferredSize().height));

        String dialogTitle = editing ? "Edit Movie" : "Register Movie";
        String submitLabel = editing ? "Save Changes" : "Register Movie";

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
            if (MovieCatalog.titleExists(titleText, editing ? existing.id() : 0)) {
                JOptionPane.showMessageDialog(this, "A movie with this title is already registered.",
                        dialogTitle, JOptionPane.WARNING_MESSAGE);
                continue;
            }

            String posterPath = Posters.store(posterFile[0]);
            if (editing) {
                MovieCatalog.update(existing.id(), titleText, description.getText(), posterPath);
            } else {
                MovieCatalog.register(titleText, description.getText(), posterPath);
            }
            refreshCatalog();
            refreshQueued();
            refreshSchedule();
            return;
        }
    }

    /** Add or edit a schedule for an already registered movie. */
    private void showScheduleDialog(Movie existing) {
        boolean editing = existing != null;
        String dialogTitle = editing ? "Edit Schedule" : "Add Schedule";

        List<CatalogMovie> registered = MovieCatalog.getAll();
        if (registered.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Register a movie first in the Movies page.",
                    dialogTitle, JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        var movieBox = new JComboBox<>(registered.toArray(new CatalogMovie[0]));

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

        var date = Theme.padded(new JTextField());
        date.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT,
                "YYYY-MM-DD  (optional \u2014 leave blank for Coming Soon)");

        var time = Theme.padded(new JTextField());
        time.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "HH:mm  (optional)");

        var openDate = Theme.padded(new JTextField());
        openDate.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "YYYY-MM-DD (default today)");

        var openTime = Theme.padded(new JTextField());
        openTime.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "HH:mm  (e.g. 12:00)");

        var price = Theme.padded(new JTextField());
        price.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "0.00");

        Set<String> takenSeats = editing ? Database.getTakenSeats(existing.id()) : Set.of();
        Set<String> stagedBlockedSeats = editing
                ? new HashSet<>(Database.getBlockedSeats(existing.id()))
                : new HashSet<>();
        var seatsSummaryLabel = Theme.muted("");
        Runnable syncSeatsSummary = () -> {
            if (stagedBlockedSeats.isEmpty()) {
                seatsSummaryLabel.setText("Blocked seats: None");
            } else {
                List<String> sorted = new ArrayList<>(stagedBlockedSeats);
                sorted.sort(SEAT_SORT);
                seatsSummaryLabel.setText("Blocked (" + sorted.size() + "): " + String.join(", ", sorted));
            }
        };

        if (editing) {
            int catalogId = MovieCatalog.idForSchedule(existing.id());
            for (CatalogMovie m : registered) {
                if (m.id() == catalogId) movieBox.setSelectedItem(m);
            }
            // Customers already booked this movie, so it cannot be swapped
            movieBox.setEnabled(takenSeats.isEmpty());
            format.setSelectedItem(existing.format());
            hall.setSelectedItem(existing.hall());
            date.setText(existing.showDate());
            time.setText(existing.showTime());
            openDate.setText(existing.openDate());
            openTime.setText(existing.openTime());
            if (existing.price() > 0) {
                price.setText(String.format("%.2f", existing.price()));
            }
            syncSeatsSummary.run();
        }

        // ---- Layout ---
        var form = new JPanel(new GridBagLayout());
        var g = new GridBagConstraints();
        g.gridx = 0;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.anchor = GridBagConstraints.WEST;

        addRow(form, g, Theme.muted("Movie"), 0);
        addRow(form, g, movieBox, 6);

        addRow(form, g, pair(Theme.muted("Format"), Theme.muted("Hall")), 12);
        addRow(form, g, pair(format, hall), 6);

        addRow(form, g, Theme.muted("Show Date"), 12);
        addRow(form, g, date, 6);

        addRow(form, g, Theme.muted("Show Time"), 10);
        addRow(form, g, time, 6);

        addRow(form, g, pair(Theme.muted("Open Date (optional)"), Theme.muted("Open Time (optional)")), 12);
        addRow(form, g, pair(openDate, openTime), 6);

        addRow(form, g, Theme.muted("Price (" + Pricing.PESO + ")"), 12);
        addRow(form, g, price, 6);

        if (editing) {
            var manageSeatsBtn = Theme.padded(new JButton("Manage Seats\u2026"));
            manageSeatsBtn.addActionListener(e -> {
                showManageSeatsDialog(
                        SwingUtilities.getWindowAncestor(form),
                        String.valueOf(movieBox.getSelectedItem()),
                        (String) format.getSelectedItem(),
                        (String) hall.getSelectedItem(),
                        takenSeats,
                        stagedBlockedSeats
                );
                syncSeatsSummary.run();
            });
            addRow(form, g, Theme.muted("Seat Management"), 12);
            addRow(form, g, manageSeatsBtn, 6);
            addRow(form, g, seatsSummaryLabel, 4);
        }

        form.setPreferredSize(new Dimension(400, form.getPreferredSize().height));
        var formScroll = new JScrollPane(form);
        formScroll.setBorder(null);
        formScroll.getVerticalScrollBar().setUnitIncrement(16);
        formScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        formScroll.setPreferredSize(new Dimension(420, Math.min(form.getPreferredSize().height + 6, 560)));

        String submitLabel = editing ? "Save Changes" : "Add Schedule";

        while (true) {
            int choice = JOptionPane.showOptionDialog(this, formScroll, dialogTitle,
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null,
                    new String[]{submitLabel, "Cancel"}, submitLabel);
            if (choice != 0) return;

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

            String openDateText = openDate.getText().trim();
            String openTimeText = openTime.getText().trim();
            boolean hasOpenDate = !openDateText.isEmpty();
            boolean hasOpenTime = !openTimeText.isEmpty();
            String normalizedOpenDate = "";
            String normalizedOpenTime = "";
            if (hasOpenDate || hasOpenTime) {
                if (isComingSoon) {
                    JOptionPane.showMessageDialog(this,
                            "Set Show Date and Show Time before scheduling a Ticket Open time.",
                            dialogTitle, JOptionPane.WARNING_MESSAGE);
                    continue;
                }
                try {
                    normalizedOpenDate = hasOpenDate
                            ? LocalDate.parse(openDateText).toString()
                            : LocalDate.now().toString();
                } catch (DateTimeParseException ex) {
                    JOptionPane.showMessageDialog(this, "Open Date must be in YYYY-MM-DD format.",
                            dialogTitle, JOptionPane.WARNING_MESSAGE);
                    continue;
                }
                try {
                    normalizedOpenTime = hasOpenTime
                            ? LocalTime.parse(openTimeText, TIME_INPUT).format(TIME_OUT)
                            : "00:00";
                } catch (DateTimeParseException ex) {
                    JOptionPane.showMessageDialog(this, "Open Time must be in HH:mm format (e.g. 12:00).",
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

            CatalogMovie chosen = (CatalogMovie) movieBox.getSelectedItem();
            String selectedFormat = (String) format.getSelectedItem();
            String selectedHall = (String) hall.getSelectedItem();

            int scheduleId;
            if (editing) {
                scheduleId = existing.id();
                Database.updateMovie(scheduleId, chosen.title(), chosen.description(), chosen.posterPath(),
                        selectedFormat, selectedHall, dateText, normalizedTime, parsedPrice, isComingSoon,
                        normalizedOpenDate, normalizedOpenTime);
                Database.updateBlockedSeats(scheduleId, stagedBlockedSeats);
            } else {
                scheduleId = Database.addMovie(chosen.title(), chosen.description(), chosen.posterPath(),
                        selectedFormat, selectedHall, dateText, normalizedTime, parsedPrice, isComingSoon,
                        normalizedOpenDate, normalizedOpenTime).id();
            }
            MovieCatalog.linkSchedule(scheduleId, chosen.id());
            refreshCatalog();
            refreshQueued();
            refreshSchedule();
            return;
        }
    }

    private void showManageSeatsDialog(
            Window owner,
            String movieTitle,
            String movieFormat,
            String movieHall,
            Set<String> takenSeats,
            Set<String> targetBlockedSeats
    ) {
        Set<String> blockedSeats = new HashSet<>(targetBlockedSeats);
        boolean directorsClub = "Director's Club".equalsIgnoreCase(movieFormat);
        int rowCount = directorsClub ? 5 : 8;
        int colsPerRow = directorsClub ? 8 : 14;
        int aisleAfter = colsPerRow / 2;

        Window effectiveOwner = owner != null ? owner : this;
        var dialog = new JDialog(effectiveOwner, "Manage Seats \u2014 " + movieTitle,
                Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);

        var headerLeft = new JPanel();
        headerLeft.setLayout(new BoxLayout(headerLeft, BoxLayout.Y_AXIS));
        headerLeft.setOpaque(false);
        var heading = Theme.title(movieTitle);
        var info = Theme.muted(movieFormat + " \u00B7 " + movieHall
                + " \u2014 Click seats to block or unblock (damaged / maintenance)");
        var countLabel = new JLabel();
        countLabel.putClientProperty(FlatClientProperties.STYLE, "foreground: " + Theme.ERROR + "; font: bold");
        for (var c : new JComponent[] { heading, info, countLabel }) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            headerLeft.add(c);
            headerLeft.add(Box.createVerticalStrut(3));
        }
        var header = new JPanel(new BorderLayout());
        header.setBorder(new EmptyBorder(16, 22, 12, 22));
        header.add(headerLeft, BorderLayout.CENTER);
        var headerWrap = new JPanel(new BorderLayout());
        headerWrap.add(header, BorderLayout.CENTER);
        headerWrap.add(new JSeparator(), BorderLayout.SOUTH);

        List<AdminSeatButton> allTiles = new ArrayList<>();
        Runnable syncCount = () -> {
            if (blockedSeats.isEmpty()) {
                countLabel.setText("Blocked seats: None");
            } else {
                List<String> sorted = new ArrayList<>(blockedSeats);
                sorted.sort(SEAT_SORT);
                countLabel.setText("Blocked seats (" + sorted.size() + "): " + String.join(", ", sorted));
            }
        };

        boolean spacious = colsPerRow <= 8;
        int seatW = spacious ? 44 : 34;
        int seatH = spacious ? 38 : 32;
        int gapX = spacious ? 10 : 6;
        int gapY = spacious ? 9 : 6;
        int aisleW = spacious ? 26 : 20;

        var rowsPanel = new JPanel();
        rowsPanel.setLayout(new BoxLayout(rowsPanel, BoxLayout.Y_AXIS));
        rowsPanel.setOpaque(false);

        for (int r = 0; r < rowCount; r++) {
            char rowChar = (char) ('A' + r);
            var rowPanel = new JPanel();
            rowPanel.setLayout(new BoxLayout(rowPanel, BoxLayout.X_AXIS));
            rowPanel.setOpaque(false);
            rowPanel.setAlignmentX(Component.CENTER_ALIGNMENT);

            rowPanel.add(seatRowLabel(rowChar));
            rowPanel.add(Box.createHorizontalStrut(12));

            for (int c = 1; c <= colsPerRow; c++) {
                String code = rowChar + String.valueOf(c);
                boolean taken = takenSeats.contains(code);
                boolean blocked = !taken && blockedSeats.contains(code);
                var btn = new AdminSeatButton(code, String.valueOf(c), taken, blocked, seatW, seatH);
                if (!taken) {
                    btn.addActionListener(e -> {
                        if (blockedSeats.contains(code)) {
                            blockedSeats.remove(code);
                            btn.setBlockedSeat(false);
                        } else {
                            blockedSeats.add(code);
                            btn.setBlockedSeat(true);
                        }
                        syncCount.run();
                    });
                }
                allTiles.add(btn);
                rowPanel.add(btn);
                if (c == aisleAfter) {
                    rowPanel.add(Box.createHorizontalStrut(aisleW));
                } else if (c < colsPerRow) {
                    rowPanel.add(Box.createHorizontalStrut(gapX));
                }
            }

            rowPanel.add(Box.createHorizontalStrut(12));
            rowPanel.add(seatRowLabel(rowChar));
            rowsPanel.add(rowPanel);
            if (r < rowCount - 1) rowsPanel.add(Box.createVerticalStrut(gapY));
        }

        var stage = new JPanel();
        stage.setLayout(new BoxLayout(stage, BoxLayout.Y_AXIS));
        stage.setBorder(new EmptyBorder(16, 20, 16, 20));
        var arc = new AdminScreenArc();
        arc.setAlignmentX(Component.CENTER_ALIGNMENT);
        rowsPanel.setAlignmentX(Component.CENTER_ALIGNMENT);
        var legend = buildManageSeatsLegend();
        legend.setAlignmentX(Component.CENTER_ALIGNMENT);
        stage.add(arc);
        stage.add(Box.createVerticalStrut(16));
        stage.add(rowsPanel);
        stage.add(Box.createVerticalStrut(18));
        stage.add(legend);

        var clearAll = Theme.padded(new JButton("Unblock All"));
        clearAll.addActionListener(e -> {
            blockedSeats.clear();
            for (AdminSeatButton tile : allTiles) tile.setBlockedSeat(false);
            syncCount.run();
        });

        var cancel = Theme.padded(new JButton("Cancel"));
        cancel.addActionListener(e -> dialog.dispose());

        var save = Theme.primary("Save Seats");
        save.addActionListener(e -> {
            targetBlockedSeats.clear();
            targetBlockedSeats.addAll(blockedSeats);
            dialog.dispose();
        });

        var footBar = new JPanel(new BorderLayout());
        footBar.setBorder(new EmptyBorder(12, 22, 14, 22));
        footBar.add(clearAll, BorderLayout.WEST);
        footBar.add(row(10, cancel, save), BorderLayout.EAST);
        var footWrap = new JPanel(new BorderLayout());
        footWrap.add(new JSeparator(), BorderLayout.NORTH);
        footWrap.add(footBar, BorderLayout.CENTER);

        var root = new JPanel(new BorderLayout());
        root.add(headerWrap, BorderLayout.NORTH);
        root.add(new JScrollPane(stage), BorderLayout.CENTER);
        root.add(footWrap, BorderLayout.SOUTH);

        syncCount.run();
        dialog.setContentPane(root);
        dialog.setSize(760, 560);
        dialog.setMinimumSize(new Dimension(640, 480));
        dialog.setLocationRelativeTo(effectiveOwner);
        dialog.setVisible(true);
    }

    private static JLabel seatRowLabel(char letter) {
        var l = Theme.muted(String.valueOf(letter));
        l.setHorizontalAlignment(SwingConstants.CENTER);
        var dim = new Dimension(18, 22);
        l.setPreferredSize(dim);
        l.setMinimumSize(dim);
        l.setMaximumSize(dim);
        l.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: bold -1");
        return l;
    }

    private static JPanel buildManageSeatsLegend() {
        var legend = new JPanel(new FlowLayout(FlowLayout.CENTER, 22, 0));
        legend.setOpaque(false);
        legend.add(seatLegendChip(new Color(0x28, 0x28, 0x38), new Color(0x3D, 0x3D, 0x52), false, "Available"));
        legend.add(seatLegendChip(new Color(0xEF, 0x44, 0x44), new Color(0xEF, 0x44, 0x44), false, "Blocked"));
        legend.add(seatLegendChip(new Color(0x18, 0x18, 0x22), new Color(0x25, 0x25, 0x33), true, "Taken"));
        return legend;
    }

    private static JPanel seatLegendChip(Color fill, Color border, boolean slash, String text) {
        var swatch = new JComponent() {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(14, 14);
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth(), h = getHeight();
                g2.setColor(fill);
                g2.fillRoundRect(0, 0, w, h, 5, 5);
                g2.setColor(border);
                g2.drawRoundRect(0, 0, w - 1, h - 1, 5, 5);
                if (slash) {
                    g2.setColor(new Color(0x3E, 0x3E, 0x52));
                    g2.drawLine(3, 3, w - 4, h - 4);
                }
                g2.dispose();
            }
        };
        var label = Theme.muted(text);
        label.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground; font: -1");
        var p = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0));
        p.setOpaque(false);
        p.add(swatch);
        p.add(label);
        return p;
    }

    private static final Comparator<String> SEAT_SORT = (a, b) -> {
        int r = Character.compare(a.charAt(0), b.charAt(0));
        if (r != 0) return r;
        int ca = 0, cb = 0;
        try { ca = Integer.parseInt(a.substring(1)); } catch (NumberFormatException ignored) {}
        try { cb = Integer.parseInt(b.substring(1)); } catch (NumberFormatException ignored) {}
        return Integer.compare(ca, cb);
    };

    private static final class AdminScreenArc extends JComponent {
        AdminScreenArc() {
            setOpaque(false);
            setPreferredSize(new Dimension(520, 38));
            setMaximumSize(new Dimension(640, 38));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int padX = Math.max(24, w / 12);
            g2.setPaint(new GradientPaint(padX, 14, new Color(0x63, 0x66, 0xF1, 35),
                    w / 2f, 8, new Color(0xA5, 0xB4, 0xFC, 235), true));
            g2.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new QuadCurve2D.Float(padX, 14, w / 2f, 2, w - padX, 14));
            g2.setFont(getFont().deriveFont(Font.BOLD, 10.5f));
            Color c = UIManager.getColor("Label.disabledForeground");
            g2.setColor(c != null ? c : new Color(0x8E, 0x8E, 0xA0));
            String cap = "S C R E E N";
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(cap, (w - fm.stringWidth(cap)) / 2, 32);
            g2.dispose();
        }
    }

    private static final class AdminSeatButton extends JButton {
        private final String colText;
        private final boolean taken;
        private boolean blocked;

        AdminSeatButton(String seatCode, String colText, boolean taken, boolean blocked, int width, int height) {
            super(colText);
            this.colText = colText;
            this.taken = taken;
            this.blocked = blocked;
            var dim = new Dimension(width, height);
            setPreferredSize(dim);
            setMinimumSize(dim);
            setMaximumSize(dim);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setFocusable(!taken);
            setEnabled(!taken);
            setRolloverEnabled(!taken);
            setCursor(taken ? Cursor.getDefaultCursor() : Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setFont(getFont().deriveFont(Font.BOLD, 11.5f));
            setToolTipText("Seat " + seatCode + " \u2014 " + (taken ? "Booked by customer" : (blocked ? "Blocked" : "Available")));
        }

        void setBlockedSeat(boolean blocked) {
            if (taken || this.blocked == blocked) return;
            this.blocked = blocked;
            String base = getToolTipText();
            int idx = base.indexOf(" \u2014 ");
            String prefix = idx >= 0 ? base.substring(0, idx) : base;
            setToolTipText(prefix + " \u2014 " + (blocked ? "Blocked" : "Available"));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight(), arc = 8;

            if (taken) {
                g2.setColor(new Color(0x18, 0x18, 0x22));
                g2.fillRoundRect(0, 0, w, h, arc, arc);
                g2.setColor(new Color(0x25, 0x25, 0x33));
                g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
                g2.setColor(new Color(0x3E, 0x3E, 0x52));
                g2.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(8, 7, w - 9, h - 8);
            } else if (blocked) {
                g2.setColor(new Color(0x5B, 0x18, 0x1C));
                g2.fillRoundRect(0, 0, w, h, arc, arc);
                g2.setColor(new Color(0xEF, 0x44, 0x44));
                g2.setStroke(new BasicStroke(1.4f));
                g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
                g2.setColor(new Color(0xFC, 0xA5, 0xA5));
                drawCenteredText(g2, w, h);
            } else {
                boolean hover = getModel().isRollover();
                g2.setColor(hover ? new Color(0x34, 0x34, 0x4A) : new Color(0x28, 0x28, 0x38));
                g2.fillRoundRect(0, 0, w, h, arc, arc);
                g2.setColor(hover ? Color.decode(Theme.ACCENT) : new Color(0x3D, 0x3D, 0x52));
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

    private void onLogOut() {
        new AdminLoginScreen().setVisible(true);
        dispose();
    }

    // ======================= Layout helpers ================================

    /** Standard page: heading, optional toolbar, body (table), optional footer. */
    private static JPanel page(String heading, JComponent toolbar, JComponent body, JComponent footer) {
        var top = new JPanel(new BorderLayout(0, 16));
        top.setBorder(new EmptyBorder(24, 24, 0, 24));
        top.add(Theme.title(heading), BorderLayout.NORTH);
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
        Theme.install();
        SwingUtilities.invokeLater(() -> new AdminPanel().setVisible(true));
    }
}