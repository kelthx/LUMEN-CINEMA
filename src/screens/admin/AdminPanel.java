package screens.admin;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatLineBorder;
import db.Database;
import db.MovieCatalog;
import model.Account;
import model.Booking;
import model.CatalogMovie;
import model.Movie;
import model.Rating;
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
import java.io.File;
import java.time.Year;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Admin Panel: Movies, Schedule, Sales, Users. Requires FlatLaf
 * (com.formdev:flatlaf) and Java 17+.
 */
public class AdminPanel extends JFrame {

    static final String[] MONTHS = { "All", "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December" };

    // ---- Session & table backing data ---------------------------------------
    private final Account currentAdmin;
    private List<CatalogMovie> catalogMovies = List.of();
    private List<Movie> scheduleMovies = List.of();
    private List<Account> accounts = List.of();

    // ---- Table models -------------------------------------------------------
    private final DefaultTableModel catalogModel = model("Movie", "Rating", "Description", "Poster", "Schedules");
    private final DefaultTableModel scheduleModel = model("Movie", "Status", "Show Date", "Show Time",
            "Open At", "Hall", "Format", "Price", "Seats Sold", "Blocked Seats");
    private final DefaultTableModel salesModel = model("Code", "Movie", "Show Date", "Time", "Seats", "Types", "Snacks",
            "Discount", "Total", "Payment", "Payment Fee", "Sold At");
    private final DefaultTableModel usersModel = model("Serial No.", "First Name", "Last Name", "Email / Username",
            "Role", "Birthdate");

    private JTable catalogTable;
    private JTable scheduleTable;
    private JTable usersTable;

    // ---- Filters & dynamic labels -------------------------------------------
    private final JTextField userSearch = Theme.padded(new JTextField(24));
    private final JLabel usersFooter = Theme.muted("0 accounts \u00B7 0 admins \u00B7 0 users");
    private final JLabel scheduleFooter = Theme.muted("0 schedules");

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
        for (var label : List.of("Movies", "Schedule", "Sales", "Users"))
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

    private JPanel schedulePage() {
        scheduleTable = createTable(scheduleModel);
        scheduleTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && scheduleTable.getSelectedRow() >= 0) {
                    onEditSchedule();
                }
            }
        });

        var add = Theme.primary("+ Add Schedule");
        add.addActionListener(e -> openScheduleDialog(null));
        var edit = Theme.padded(new JButton("Edit Schedule"));
        edit.addActionListener(e -> onEditSchedule());
        var delete = Theme.padded(new JButton("Delete Schedule"));
        delete.addActionListener(e -> onDeleteSchedule());
        var refresh = Theme.padded(new JButton("Refresh"));
        refresh.addActionListener(e -> refreshSchedule());

        return page("Schedule", null, wrapTable(scheduleTable),
                row(10, add, edit, delete, refresh, scheduleFooter));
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
        usersTable = createTable(usersModel);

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
        var delete = Theme.padded(new JButton("Delete Account"));
        delete.addActionListener(e -> onDeleteAccount());

        return page("User Accounts",
                row(8, Theme.muted("Search:"), userSearch, clear, refresh, delete),
                wrapTable(usersTable),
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
                    m.rating().code(),
                    m.description(),
                    poster,
                    m.scheduleCount()
            });
        }
    }

    /** Sort rank for the Schedule tab: not yet open first, then live, then ended. */
    private static int scheduleRank(Movie m) {
        if (Database.isMovieEnded(m)) return 2;
        return Database.isMovieComingSoon(m) ? 0 : 1;
    }

    /** Lists every schedule: not yet open first, then live, with ended ones at the bottom. */
    private void refreshSchedule() {
        List<Movie> all = new ArrayList<>(Database.getAllMovies());
        all.sort(Comparator.comparingInt(AdminPanel::scheduleRank));
        scheduleMovies = all;
        scheduleModel.setRowCount(0);

        int comingSoonOrScheduled = 0;
        int liveCount = 0;
        int endedCount = 0;

        for (Movie m : scheduleMovies) {
            int rank = scheduleRank(m);
            if (rank == 2) endedCount++;
            else if (rank == 0) comingSoonOrScheduled++;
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

            scheduleModel.addRow(new Object[] {
                    m.title(),
                    statusText,
                    showDateText,
                    showTimeText,
                    openAtText,
                    m.hall(),
                    m.format(),
                    priceText,
                    m.seatsSold(),
                    blockedText
            });
        }

        scheduleFooter.setText(String.format("%d %s \u00B7 %d queued / coming soon \u00B7 %d live \u00B7 %d ended",
                scheduleMovies.size(), scheduleMovies.size() == 1 ? "schedule" : "schedules",
                comingSoonOrScheduled, liveCount, endedCount));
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
        accounts = Database.getAccounts(userSearch.getText());
        usersModel.setRowCount(0);
        for (Account a : accounts) {
            usersModel.addRow(new Object[] {
                    a.serialNo(),
                    a.firstName(),
                    a.lastName(),
                    a.identifier(),
                    a.role(),
                    a.birthDate() == null ? "\u2014" : a.birthDate().toString()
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
        Movie selected = selectedRow(scheduleTable, scheduleMovies);
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Select a schedule row first.", "Edit Schedule",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        openScheduleDialog(selected);
    }

    private void openScheduleDialog(Movie existing) {
        if (ScheduleDialog.show(this, existing)) {
            refreshCatalog();
            refreshSchedule();
        }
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
            refreshSchedule();
        }
    }

    private void onDeleteAccount() {
        Account selected = selectedRow(usersTable, accounts);
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Select an account row first.", "Delete Account",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (currentAdmin != null && selected.id() == currentAdmin.id()) {
            JOptionPane.showMessageDialog(this, "You cannot delete the account you are currently logged in with.",
                    "Delete Account", JOptionPane.WARNING_MESSAGE);
            return;
        }

        int confirm = JOptionPane.showConfirmDialog(
                this,
                "Delete \"" + selected.firstName() + " " + selected.lastName() + "\" ("
                        + selected.identifier() + ")?\n"
                        + "Their bookings will also be removed.",
                "Confirm Delete",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION)
            return;

        try {
            Database.deleteAccount(selected.id());
        } catch (IllegalArgumentException e) {
            JOptionPane.showMessageDialog(this, e.getMessage(), "Delete Account", JOptionPane.WARNING_MESSAGE);
        }
        refreshUsers();
        refreshSales();
        refreshSchedule();
    }

    private static <T> T selectedRow(JTable table, List<T> items) {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0)
            return null;
        int modelRow = table.convertRowIndexToModel(viewRow);
        return (modelRow >= 0 && modelRow < items.size()) ? items.get(modelRow) : null;
    }

    /** Register or edit a movie: poster, title, description and rating. */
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

        var ratingBox = new JComboBox<>(Rating.values());

        if (editing) {
            movieTitle.setText(existing.title());
            description.setText(existing.description());
            ratingBox.setSelectedItem(existing.rating());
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
        addRow(form, g, Theme.muted("Rating"), 12);
        addRow(form, g, ratingBox, 6);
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

            Rating rating = (Rating) ratingBox.getSelectedItem();
            String posterPath = Posters.store(posterFile[0]);
            if (editing) {
                MovieCatalog.update(existing.id(), titleText, description.getText(), posterPath, rating);
            } else {
                MovieCatalog.register(titleText, description.getText(), posterPath, rating);
            }
            refreshCatalog();
            refreshSchedule();
            return;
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
    static JPanel row(int gap, JComponent... items) {
        var p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.X_AXIS));
        for (int i = 0; i < items.length; i++) {
            if (i > 0)
                p.add(Box.createHorizontalStrut(gap));
            // Labels keep a flexible width so their text is not cut off after it changes
            if (!(items[i] instanceof JLabel))
                items[i].setMaximumSize(items[i].getPreferredSize());
            items[i].setAlignmentY(Component.CENTER_ALIGNMENT);
            p.add(items[i]);
        }
        p.add(Box.createHorizontalGlue());
        return p;
    }

    static JPanel pair(JComponent a, JComponent b) {
        var p = new JPanel(new GridLayout(1, 2, 12, 0));
        p.add(a);
        p.add(b);
        return p;
    }

    static void addRow(JPanel p, GridBagConstraints g, JComponent c, int topGap) {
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