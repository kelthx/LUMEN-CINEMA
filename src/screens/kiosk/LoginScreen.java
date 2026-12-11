package screens.kiosk;

import com.formdev.flatlaf.FlatClientProperties;
import db.Database;
import model.Account;
import utils.CapsLockHint;
import utils.Theme;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;

/** Login screen. Requires FlatLaf (com.formdev:flatlaf) and Java 17+. */
public class LoginScreen extends JFrame {

    private final JTextField email = Theme.padded(new JTextField());
    private final JPasswordField password = Theme.padded(new JPasswordField());
    private final JLabel error = new JLabel(" ");
    private final JButton logIn = new JButton("Log In");
    private final JButton createAccount = new JButton("Create Account");

    public LoginScreen() {
        this(null);
    }

    public LoginScreen(String prefillEmail) {
        super("Log In");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        email.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "you@example.com");
        if (prefillEmail != null && !prefillEmail.isBlank()) {
            email.setText(prefillEmail);
        }
        password.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Enter your password");
        error.putClientProperty(FlatClientProperties.STYLE, "foreground: " + Theme.ERROR);

        Theme.padded(logIn);
        Theme.padded(createAccount);

        logIn.addActionListener(e -> onLogIn());
        createAccount.addActionListener(e -> onCreateAccount());
        getRootPane().setDefaultButton(logIn);

        setContentPane(buildRoot());
        setSize(440, 580);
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

        addRow(card, g, Theme.title("Welcome back"), 0);
        addRow(card, g, Theme.muted("Log in to continue"), 4);
        addRow(card, g, Theme.muted("Email"), 28);
        addRow(card, g, email, 6);
        addRow(card, g, Theme.muted("Password"), 16);
        addRow(card, g, password, 6);
        addRow(card, g, new CapsLockHint(password), 4);
        addRow(card, g, error, 4);
        addRow(card, g, logIn, 10);
        addRow(card, g, createAccount, 10);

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
        String emailText = email.getText().trim();
        char[] pw = password.getPassword();
        try {
            if (emailText.isEmpty() || pw.length == 0) {
                error.setText("Enter your email and password.");
                return;
            }
            Account account = Database.authenticate(emailText, pw, Database.ROLE_USER);
            if (account == null) {
                error.setText("Invalid email or password.");
                return;
            }
            error.setText(" ");
            new HomeScreen(account).setVisible(true);
            dispose();
        } finally {
            Arrays.fill(pw, '\0');
        }
    }

    private void onCreateAccount() {
        new CreateAccountScreen().setVisible(true);
        dispose();
    }

    public static void main(String[] args) {
        Database.init();
        Theme.install();
        SwingUtilities.invokeLater(() -> new LoginScreen().setVisible(true));
    }
}