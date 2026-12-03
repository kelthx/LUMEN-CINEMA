import db.Database;
import screens.admin.AdminLoginScreen;

import javax.swing.SwingUtilities;

/**
 * Entry point for the Lumen Cinema Admin application.
 */
public class AdminMain {
    public static void main(String[] args) {
        Database.init();
        AdminLoginScreen.installTheme();
        SwingUtilities.invokeLater(() -> new AdminLoginScreen().setVisible(true));
    }
}
