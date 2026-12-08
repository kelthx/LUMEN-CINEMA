package screens.kiosk;

import com.formdev.flatlaf.FlatClientProperties;
import db.Database;
import model.Account;
import utils.Theme;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;

/** Create Account screen. Requires FlatLaf (com.formdev:flatlaf) and Java 17+. */
public class CreateAccountScreen extends JFrame {

    private final JTextField lastName = Theme.padded(new JTextField());
    private final JTextField firstName = Theme.padded(new JTextField());
    private final JTextField email = Theme.padded(new JTextField());
    private final JPasswordField password = Theme.padded(new JPasswordField());
    private final JPasswordField confirm = Theme.padded(new JPasswordField());
    private final JLabel error = new JLabel(" ");
    private final JButton create = new JButton("Create Account");
    private final JButton back = new JButton("Back to Log In");

    public CreateAccountScreen() {
        super("Create Account");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        lastName.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Doe");
        firstName.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Jane");
        email.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "you@example.com");
        password.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "At least 8 characters");
        confirm.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Re-enter your password");
        password.putClientProperty("JPasswordField.showRevealButton", true);
        confirm.putClientProperty("JPasswordField.showRevealButton", true);
        error.putClientProperty(FlatClientProperties.STYLE, "foreground: " + Theme.ERROR);

        Theme.padded(create);
        Theme.padded(back);
        create.addActionListener(e -> onCreateAccount());
        back.addActionListener(e -> onBack());
        getRootPane().setDefaultButton(create);

        setContentPane(buildRoot());
        setSize(440, 700);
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

        addRow(card, g, Theme.title("Create account"), 0);
        addRow(card, g, Theme.muted("It only takes a minute"), 4);
        addRow(card, g, pair(Theme.muted("Last name"), Theme.muted("First name")), 24);
        addRow(card, g, pair(lastName, firstName), 6);
        addRow(card, g, Theme.muted("Email"), 14);
        addRow(card, g, email, 6);
        addRow(card, g, Theme.muted("Password"), 14);
        addRow(card, g, password, 6);
        addRow(card, g, Theme.muted("Confirm password"), 14);
        addRow(card, g, confirm, 6);
        addRow(card, g, error, 12);
        addRow(card, g, create, 8);
        addRow(card, g, back, 10);

        card.setPreferredSize(new Dimension(340, card.getPreferredSize().height));

        var root = new JPanel(new GridBagLayout());
        root.add(card);
        return root;
    }

    private static void addRow(JPanel p, GridBagConstraints g, JComponent c, int topGap) {
        g.insets = new Insets(topGap, 0, 0, 0);
        p.add(c, g);
    }

    private static JPanel pair(JComponent a, JComponent b) {
        var p = new JPanel(new GridLayout(1, 2, 12, 0));
        p.add(a);
        p.add(b);
        return p;
    }

    private String validateForm() {
        if (lastName.getText().isBlank() || firstName.getText().isBlank()) return "Enter your first and last name.";
        if (!email.getText().trim().matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) return "Enter a valid email address.";
        if (password.getPassword().length < 8) return "Password must be at least 8 characters.";
        if (!Arrays.equals(password.getPassword(), confirm.getPassword())) return "Passwords do not match.";
        return null;
    }

    private void onCreateAccount() {
        String problem = validateForm();
        if (problem != null) {
            error.setText(problem);
            return;
        }

        char[] pw = password.getPassword();
        try {
            Account created = Database.createUserAccount(
                    firstName.getText(),
                    lastName.getText(),
                    email.getText(),
                    pw
            );
            error.setText(" ");
            JOptionPane.showMessageDialog(
                    this,
                    "Account created!\nYou can now log in.",
                    "Account Created",
                    JOptionPane.INFORMATION_MESSAGE
            );
            new LoginScreen(created.identifier()).setVisible(true);
            dispose();
        } catch (IllegalArgumentException ex) {
            error.setText(ex.getMessage());
        } finally {
            Arrays.fill(pw, '\0');
        }
    }

    private void onBack() {
        new LoginScreen().setVisible(true);
        dispose();
    }

    public static void main(String[] args) {
        Database.init();
        Theme.install();
        SwingUtilities.invokeLater(() -> new CreateAccountScreen().setVisible(true));
    }
}
