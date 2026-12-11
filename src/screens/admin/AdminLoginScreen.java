package screens.admin;

import com.formdev.flatlaf.FlatClientProperties;
import db.Database;
import model.Account;
import utils.CapsLockHint;
import utils.Theme;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;

/**
 * Admin Login screen (separate launcher). Requires FlatLaf
 * (com.formdev:flatlaf) and Java 17+.
 */
public class AdminLoginScreen extends JFrame {

    private final JTextField username = Theme.padded(new JTextField());
    private final JPasswordField password = Theme.padded(new JPasswordField());
    private final JLabel error = new JLabel(" ");
    private final JButton logIn = new JButton("Log In");

    public AdminLoginScreen() {
        super("Lumen Cinema Admin");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        username.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Enter your username");
        password.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Enter your password");
        error.putClientProperty(FlatClientProperties.STYLE, "foreground: " + Theme.ERROR);

        Theme.padded(logIn);
        logIn.addActionListener(e -> onLogIn());
        getRootPane().setDefaultButton(logIn);

        setContentPane(buildRoot());
        setSize(440, 540);
        setLocationRelativeTo(null);
        Theme.fullscreen(this);
    }

    private JPanel buildRoot() {
        var card = new JPanel(new GridBagLayout());
        var g = new GridBagConstraints();
        g.gridx = 0;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.anchor = GridBagConstraints.WEST;

        var brand = new JLabel("LUMEN CINEMA \u00B7 ADMIN");
        brand.putClientProperty(FlatClientProperties.STYLE, "foreground: " + Theme.ACCENT + "; font: bold");

        addRow(card, g, brand, 0);
        addRow(card, g, Theme.title("Admin sign in"), 8);
        addRow(card, g, Theme.muted("Authorized staff only"), 4);
        addRow(card, g, Theme.muted("Username"), 28);
        addRow(card, g, username, 6);
        addRow(card, g, Theme.muted("Password"), 16);
        addRow(card, g, password, 6);
        addRow(card, g, new CapsLockHint(password), 4);
        addRow(card, g, error, 4);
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
        Theme.install();
        SwingUtilities.invokeLater(() -> new AdminLoginScreen().setVisible(true));
    }
}