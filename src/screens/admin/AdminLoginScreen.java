package screens.admin;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import db.Database;
import model.Account;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;
import java.util.Map;

/**
 * Admin Login screen (separate launcher). Requires FlatLaf
 * (com.formdev:flatlaf) and Java 17+.
 */
public class AdminLoginScreen extends JFrame {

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

    private final JTextField username = padded(new JTextField());
    private final JPasswordField password = padded(new JPasswordField());
    private final JLabel error = new JLabel(" ");
    private final JButton logIn = new JButton("Log In");

    public AdminLoginScreen() {
        super("Lumen Cinema Admin");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        username.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Enter your username");
        password.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Enter your password");
        password.putClientProperty("JPasswordField.showRevealButton", true);
        error.putClientProperty(FlatClientProperties.STYLE, "foreground: #F87171");

        padded(logIn);
        logIn.addActionListener(e -> onLogIn());
        getRootPane().setDefaultButton(logIn);

        setContentPane(buildRoot());
        setSize(440, 540);
        setLocationRelativeTo(null);
    }

    private JPanel buildRoot() {
        var card = new JPanel(new GridBagLayout());
        var g = new GridBagConstraints();
        g.gridx = 0;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.anchor = GridBagConstraints.WEST;

        var brand = new JLabel("LUMEN CINEMA \u00B7 ADMIN");
        brand.putClientProperty(FlatClientProperties.STYLE, "foreground: " + ACCENT + "; font: bold");

        addRow(card, g, brand, 0);
        addRow(card, g, title("Admin sign in"), 8);
        addRow(card, g, muted("Authorized staff only"), 4);
        addRow(card, g, muted("Username"), 28);
        addRow(card, g, username, 6);
        addRow(card, g, muted("Password"), 16);
        addRow(card, g, password, 6);
        addRow(card, g, error, 12);
        addRow(card, g, logIn, 10);

        card.setPreferredSize(new Dimension(340, card.getPreferredSize().height));

        var root = new JPanel(new GridBagLayout());
        root.add(card);
        return root;
    }

    private static void addRow(JPanel p, GridBagConstraints g, JComponent c, int topGap) {
        g.insets = new Insets(topGap, 0, 0, 0);
        p.add(c, g);
    }

    private void onLogIn() {
        String userText = username.getText().trim();
        char[] pw = password.getPassword();
        try {
            if (userText.isEmpty() || pw.length == 0) {
                error.setText("Enter your username and password.");
                return;
            }
            Account admin = Database.authenticate(userText, pw, Database.ROLE_ADMIN);
            if (admin == null) {
                error.setText("Invalid admin username or password.");
                return;
            }
            error.setText(" ");
            new AdminPanel(admin).setVisible(true);
            dispose();
        } finally {
            Arrays.fill(pw, '\0');
        }
    }

    public static void main(String[] args) {
        Database.init();
        installTheme();
        SwingUtilities.invokeLater(() -> new AdminLoginScreen().setVisible(true));
    }
}