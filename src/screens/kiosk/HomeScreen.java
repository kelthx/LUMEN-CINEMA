package screens.kiosk;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import db.Database;
import model.Account;
import model.Booking;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.Map;

/**
 * Home / Dashboard screen. Requires FlatLaf (com.formdev:flatlaf) and Java 17+.
 */
public class HomeScreen extends JFrame {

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

    private final Account currentUser;
    private final JButton buyTickets = new JButton("Buy Tickets");
    private final JButton myBookings = new JButton("My Bookings");
    private final JButton logOut = new JButton("Log Out");

    public HomeScreen() {
        this(Database.getDefaultAccountByRole(Database.ROLE_USER));
    }

    public HomeScreen(Account currentUser) {
        super("Lumen Cinema");
        this.currentUser = currentUser;
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        padded(buyTickets);
        padded(myBookings);
        padded(logOut);

        buyTickets.addActionListener(e -> onBuyTickets());
        myBookings.addActionListener(e -> onMyBookings());
        logOut.addActionListener(e -> onLogOut());
        getRootPane().setDefaultButton(buyTickets);

        setContentPane(buildRoot());
        setSize(440, 560);
        setLocationRelativeTo(null);
    }

    private JPanel buildRoot() {
        var card = new JPanel(new GridBagLayout());
        var g = new GridBagConstraints();
        g.gridx = 0;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.anchor = GridBagConstraints.WEST;

        var brand = new JLabel("LUMEN CINEMA");
        brand.putClientProperty(FlatClientProperties.STYLE, "foreground: " + ACCENT + "; font: bold");

        String greeting = currentUser != null
                ? "Hi, " + currentUser.firstName()
                : "Hi, Guest";
        String sub = currentUser != null
                ? currentUser.serialNo() + " \u00B7 What would you like to do today?"
                : "What would you like to do today?";

        addRow(card, g, brand, 0);
        addRow(card, g, title(greeting), 8);
        addRow(card, g, muted(sub), 4);
        addRow(card, g, buyTickets, 36);
        addRow(card, g, myBookings, 10);
        addRow(card, g, logOut, 10);

        card.setPreferredSize(new Dimension(340, card.getPreferredSize().height));

        var root = new JPanel(new GridBagLayout());
        root.add(card);
        return root;
    }

    private static void addRow(JPanel p, GridBagConstraints g, JComponent c, int topGap) {
        g.insets = new Insets(topGap, 0, 0, 0);
        p.add(c, g);
    }

    private void onBuyTickets() {
        new MovieSelectionScreen(currentUser).setVisible(true);
        dispose();
    }

    private void onMyBookings() {
        if (currentUser == null) {
            JOptionPane.showMessageDialog(this, "No active user session.", "My Bookings",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        List<Booking> bookings = Database.getBookingsByAccount(currentUser.id());
        if (bookings.isEmpty()) {
            JOptionPane.showMessageDialog(this, "You have no bookings yet.", "My Bookings",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        var sb = new StringBuilder();
        for (Booking b : bookings) {
            sb.append(String.format("%s | %s (%s %s) | Seats: %s | \u20B1%.2f | %s%n",
                    b.code(), b.movieTitle(), b.showDate(), b.showTime(),
                    b.seats(), b.total(), b.status()));
        }
        var area = new JTextArea(sb.toString(), 8, 46);
        area.setEditable(false);
        JOptionPane.showMessageDialog(this, new JScrollPane(area), "My Bookings", JOptionPane.PLAIN_MESSAGE);
    }

    private void onLogOut() {
        new LoginScreen().setVisible(true);
        dispose();
    }

    public static void main(String[] args) {
        Database.init();
        installTheme();
        SwingUtilities.invokeLater(() -> new HomeScreen().setVisible(true));
    }
}
