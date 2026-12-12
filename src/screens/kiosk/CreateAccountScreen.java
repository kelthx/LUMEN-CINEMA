package screens.kiosk;

import com.formdev.flatlaf.FlatClientProperties;
import db.Database;
import model.Account;
import utils.CapsLockHint;
import utils.Theme;

import javax.swing.*;
import java.awt.*;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Arrays;

/** Create Account screen. Requires FlatLaf (com.formdev:flatlaf) and Java 17+. */
public class CreateAccountScreen extends JFrame {

    private static final String[] MONTH_NAMES = { "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December" };
    private static final int MAX_AGE_YEARS = 110;

    private final JTextField lastName = Theme.padded(new JTextField());
    private final JTextField firstName = Theme.padded(new JTextField());
    private final JTextField email = Theme.padded(new JTextField());
    private final JComboBox<String> birthMonth = new JComboBox<>(monthItems());
    private final JComboBox<String> birthDay = new JComboBox<>(dayItems());
    private final JComboBox<String> birthYear = new JComboBox<>(yearItems());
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
        error.putClientProperty(FlatClientProperties.STYLE, "foreground: " + Theme.ERROR);

        Theme.padded(create);
        Theme.padded(back);
        create.addActionListener(e -> onCreateAccount());
        back.addActionListener(e -> onBack());
        getRootPane().setDefaultButton(create);

        setContentPane(buildRoot());
        setSize(440, 780);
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

        var birthRow = new JPanel(new GridLayout(1, 3, 8, 0));
        birthRow.add(birthMonth);
        birthRow.add(birthDay);
        birthRow.add(birthYear);

        addRow(card, g, Theme.title("Create account"), 0);
        addRow(card, g, Theme.muted("It only takes a minute"), 4);
        addRow(card, g, pair(Theme.muted("Last name"), Theme.muted("First name")), 24);
        addRow(card, g, pair(lastName, firstName), 6);
        addRow(card, g, Theme.muted("Email"), 14);
        addRow(card, g, email, 6);
        addRow(card, g, Theme.muted("Birthdate"), 14);
        addRow(card, g, birthRow, 6);
        addRow(card, g, Theme.muted("Password"), 14);
        addRow(card, g, password, 6);
        addRow(card, g, new CapsLockHint(password), 4);
        addRow(card, g, Theme.muted("Confirm password"), 4);
        addRow(card, g, confirm, 6);
        addRow(card, g, new CapsLockHint(confirm), 4);
        addRow(card, g, error, 4);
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

    private static String[] monthItems() {
        var items = new String[13];
        items[0] = "Month";
        System.arraycopy(MONTH_NAMES, 0, items, 1, 12);
        return items;
    }

    private static String[] dayItems() {
        var items = new String[32];
        items[0] = "Day";
        for (int i = 1; i <= 31; i++) {
            items[i] = String.valueOf(i);
        }
        return items;
    }

    private static String[] yearItems() {
        int thisYear = LocalDate.now().getYear();
        var items = new String[MAX_AGE_YEARS + 2];
        items[0] = "Year";
        for (int i = 0; i <= MAX_AGE_YEARS; i++) {
            items[i + 1] = String.valueOf(thisYear - i);
        }
        return items;
    }

    /** Returns the chosen birthdate, or null when it is incomplete or not a real calendar date. */
    private LocalDate selectedBirthdate() {
        if (birthMonth.getSelectedIndex() <= 0 || birthDay.getSelectedIndex() <= 0
                || birthYear.getSelectedIndex() <= 0) {
            return null;
        }
        try {
            return LocalDate.of(
                    Integer.parseInt((String) birthYear.getSelectedItem()),
                    birthMonth.getSelectedIndex(),
                    birthDay.getSelectedIndex());
        } catch (DateTimeException | NumberFormatException ex) {
            return null;
        }
    }

    private String validateForm() {
        if (lastName.getText().isBlank() || firstName.getText().isBlank()) return "Enter your first and last name.";
        if (!email.getText().trim().matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) return "Enter a valid email address.";
        if (birthMonth.getSelectedIndex() <= 0 || birthDay.getSelectedIndex() <= 0
                || birthYear.getSelectedIndex() <= 0) {
            return "Select your birthdate.";
        }
        LocalDate birthdate = selectedBirthdate();
        if (birthdate == null) return "Enter a valid birthdate.";
        if (birthdate.isAfter(LocalDate.now())) return "Birthdate cannot be in the future.";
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
                    pw,
                    selectedBirthdate()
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