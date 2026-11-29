package screens.kiosk;
import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.*;
import java.awt.*;
import java.util.Map;

/** Login screen. Requires FlatLaf (com.formdev:flatlaf) and Java 17+. */
public class LoginScreen extends JFrame {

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

    private final JTextField email = padded(new JTextField());
    private final JPasswordField password = padded(new JPasswordField());
    private final JButton logIn = new JButton("Log In");
    private final JButton createAccount = new JButton("Create Account");

    public LoginScreen() {
        super("Log In");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        email.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "you@example.com");
        password.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Enter your password");
        password.putClientProperty("JPasswordField.showRevealButton", true);

        padded(logIn);
        padded(createAccount);

        logIn.addActionListener(e -> onLogIn());
        createAccount.addActionListener(e -> onCreateAccount());
        getRootPane().setDefaultButton(logIn);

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

        addRow(card, g, title("Welcome back"), 0);
        addRow(card, g, muted("Log in to continue"), 4);
        addRow(card, g, muted("Email"), 28);
        addRow(card, g, email, 6);
        addRow(card, g, muted("Password"), 16);
        addRow(card, g, password, 6);
        addRow(card, g, logIn, 28);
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
        System.out.println("Log in: " + email.getText());
    }

    private void onCreateAccount() {
        System.out.println("Open Create Account screen");
    }

    public static void main(String[] args) {
        installTheme();
        SwingUtilities.invokeLater(() -> new LoginScreen().setVisible(true));
    }
}
