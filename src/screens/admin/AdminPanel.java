package screens.admin;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.ui.FlatLineBorder;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.time.Year;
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

    static void installTheme() {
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

    // ---- Table models (empty on purpose; fill from the database later) -----
    private final DefaultTableModel usersModel = model("Serial No.", "First Name", "Last Name", "Email / Username");
    private final DefaultTableModel salesModel = model("Code", "Movie", "Show Date", "Time", "Seats", "Types", "Snacks",
            "Discount", "Total", "Payment", "Payment Fee", "Sold At");
    private final DefaultTableModel scheduleModel = model("Movie", "Date", "Time", "Hall", "Format", "Price",
            "Seats Sold");

    // ---- Filters ------------------------------------------------------------
    private final JTextField userSearch = padded(new JTextField(24));
    private final JTextField salesCode = padded(new JTextField(10));
    private final JComboBox<String> dayBox = new JComboBox<>(days());
    private final JComboBox<String> monthBox = new JComboBox<>(MONTHS);
    private final JComboBox<String> yearBox = new JComboBox<>(years());

    // ---- Navigation ---------------------------------------------------------
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final List<JButton> navButtons = new ArrayList<>();

    public AdminPanel() {
        super("Lumen Cinema \u2014 Admin Panel");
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

        var footer = new JPanel(new GridLayout(0, 1, 0, 4));
        footer.setOpaque(false);
        footer.add(muted("<username>"));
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
    }

    // ======================= Pages =========================================

    private JPanel queuedPage() {
        var soon = muted("Coming soon");
        soon.setHorizontalAlignment(SwingConstants.CENTER);
        return page("Queued", null, soon, null);
    }

    private JPanel schedulePage() {
        var add = primary("+ Add Movie");
        add.addActionListener(e -> onAddShowtime());
        var refresh = padded(new JButton("Refresh"));
        refresh.addActionListener(e -> System.out.println("Refresh schedule"));

        return page("Schedule", null, tableOf(scheduleModel), row(10, add, refresh));
    }

    private JPanel salesPage() {
        var stats = new JPanel(new GridLayout(1, 4, 12, 0));
        for (var period : List.of("Today", "This Week", "This Month", "This Year"))
            stats.add(statCard(period));

        salesCode.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Transaction code");
        var clear = padded(new JButton("Clear"));
        clear.addActionListener(e -> {
            salesCode.setText("");
            dayBox.setSelectedIndex(0);
            monthBox.setSelectedIndex(0);
            yearBox.setSelectedIndex(0);
        });
        var refresh = padded(new JButton("Refresh"));
        refresh.addActionListener(e -> System.out.println("Refresh sales"));

        var filters = row(8,
                muted("Code:"), salesCode,
                muted("Day:"), dayBox,
                muted("Month:"), monthBox,
                muted("Year:"), yearBox,
                clear, refresh);

        var toolbar = new JPanel(new BorderLayout(0, 16));
        toolbar.add(stats, BorderLayout.NORTH);
        toolbar.add(filters, BorderLayout.CENTER);

        var revenue = new JLabel("Revenue: " + PESO + "0.00");
        revenue.putClientProperty(FlatClientProperties.STYLE, "foreground: " + ACCENT + "; font: bold");
        var discounts = new JLabel("Discounts: -" + PESO + "0.00");
        discounts.putClientProperty(FlatClientProperties.STYLE, "foreground: " + GREEN);

        return page("Sales History", toolbar, tableOf(salesModel),
                row(20, muted("0 results"), revenue, new JLabel("Tickets: 0"), discounts));
    }

    private JPanel usersPage() {
        userSearch.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Search by name or email");
        var clear = padded(new JButton("Clear"));
        clear.addActionListener(e -> userSearch.setText(""));
        var refresh = padded(new JButton("Refresh"));
        refresh.addActionListener(e -> System.out.println("Refresh users"));

        return page("User Accounts",
                row(8, muted("Search:"), userSearch, clear, refresh),
                tableOf(usersModel),
                row(0, muted("0 accounts \u00B7 0 admins \u00B7 0 users")));
    }

    private JPanel statCard(String period) {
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
        return card;
    }

    // ======================= Dialogs & actions =============================

    // ---- Format → Hall mapping ------------------------------------------------
    private static final String[] HALLS_REGULAR = { "Cinema 1", "Cinema 2", "Cinema 3", "Cinema 4" };
    private static final String[] HALLS_LSF = { "Cinema 5" };
    private static final String[] HALLS_DC = { "Director's Club 1 (Cinema 7)", "Director's Club 2 (Cinema 8)" };
    private static final String[] FORMATS = { "Regular", "Large Screen Format", "Director's Club" };
    // --------------------------------------------------------------------------

    private void onAddShowtime() {
        // ---- Poster picker state ---
        final File[] posterFile = {null};

        // ---- Poster thumbnail + pick button ---
        var posterThumb = new JLabel("No image selected");
        posterThumb.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: italic");
        posterThumb.setHorizontalAlignment(SwingConstants.CENTER);
        posterThumb.setPreferredSize(new Dimension(340, 36));

        var posterBtn = new JButton("Choose Poster…");
        posterBtn.putClientProperty(FlatClientProperties.STYLE,
                "margin: " + FIELD_PAD + ",12," + FIELD_PAD + ",12");
        posterBtn.addActionListener(e -> {
            var chooser = new JFileChooser(
                    new File("src" + File.separator + "assets" + File.separator + "posters"));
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

        // Hall dropdown — options depend on format selection
        var hall = new JComboBox<>(HALLS_REGULAR);

        format.addActionListener(e -> {
            hall.removeAllItems();
            String[] options = switch (format.getSelectedIndex()) {
                case 1  -> HALLS_LSF;
                case 2  -> HALLS_DC;
                default -> HALLS_REGULAR;
            };
            for (var h : options) hall.addItem(h);
        });

        var date = padded(new JTextField());
        date.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "YYYY-MM-DD  (optional — leave blank for Coming Soon)");

        var time = padded(new JTextField());
        time.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "HH:mm  (optional)");

        var price = padded(new JTextField());
        price.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "0.00");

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

        addRow(form, g, muted("Movie Title"), 14);
        addRow(form, g, movieTitle, 6);

        addRow(form, g, muted("Description"), 14);
        addRow(form, g, descScroll, 6);

        addRow(form, g, pair(muted("Format"), muted("Hall")), 14);
        addRow(form, g, pair(format, hall), 6);

        addRow(form, g, muted("Show Date"), 14);
        addRow(form, g, date, 6);

        addRow(form, g, muted("Show Time"), 10);
        addRow(form, g, time, 6);

        addRow(form, g, muted("Price (" + PESO + ")"), 14);
        addRow(form, g, price, 6);

        form.setPreferredSize(new Dimension(380, form.getPreferredSize().height));

        int choice = JOptionPane.showOptionDialog(this, form, "Add Movie",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null,
                new String[]{"Add Movie", "Cancel"}, "Add Movie");

        if (choice == 0) {
            boolean isComingSoon = date.getText().isBlank() || time.getText().isBlank();
            System.out.printf("Add movie: title=%s | format=%s | hall=%s | date=%s | time=%s | price=%s | comingSoon=%s | poster=%s%n",
                    movieTitle.getText(), format.getSelectedItem(), hall.getSelectedItem(),
                    date.getText(), time.getText(), price.getText(), isComingSoon,
                    posterFile[0] != null ? posterFile[0].getName() : "none");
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

    private static JScrollPane tableOf(DefaultTableModel m) {
        var t = new JTable(m);
        t.putClientProperty(FlatClientProperties.STYLE,
                "rowHeight: 36; showHorizontalLines: true; showVerticalLines: false; cellMargins: 2,12,2,12");
        t.setFillsViewportHeight(true);
        t.setAutoCreateRowSorter(true);
        t.getTableHeader().setReorderingAllowed(false);
        t.getTableHeader().putClientProperty(FlatClientProperties.STYLE,
                "height: 36; font: bold; cellMargins: 2,12,2,12");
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
        installTheme();
        SwingUtilities.invokeLater(() -> new AdminPanel().setVisible(true));
    }
}
