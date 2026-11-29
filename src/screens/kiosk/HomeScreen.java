package screens.kiosk;
import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.*;
import java.awt.*;
import java.util.Map;

/** Home / Dashboard screen. Requires FlatLaf (com.formdev:flatlaf) and Java 17+. */
public class HomeScreen extends JFrame {

    // ---- Shared style: copy this block into every screen -------------------
    static final String ACCENT = "#6366F1";   // indigo
    static final int ARC = 12;                // corner radius
    static final int FIELD_PAD = 10;          // vertical padding in inputs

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

    private final JButton buyTickets = new JButton("Buy Tickets");
    private final JButton myBookings = new JButton("My Bookings");
    private final JButton logOut = new JButton("Log Out");

    public HomeScreen() {
        super("Lumen Cinema");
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

        addRow(card, g, brand, 0);
        addRow(card, g, title("Hi, <First Name>"), 8);
        addRow(card, g, muted("What would you like to do today?"), 4);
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
        new MovieSelectionScreen().setVisible(true);
        dispose();
    }

    private void onMyBookings() {
        System.out.println("Open My Bookings screen");
    }

    private void onLogOut() {
        new LoginScreen().setVisible(true);
        dispose();
    }

    public static void main(String[] args) {
        installTheme();
        SwingUtilities.invokeLater(() -> new HomeScreen().setVisible(true));
    }
}