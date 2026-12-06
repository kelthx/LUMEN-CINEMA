import db.Database;
import utils.Theme;

import javax.swing.SwingUtilities;

/**
 * Entry point for the Lumen Cinema Admin application.
 */
public class AdminMain {
    public static void main(String[] args) {
        Database.init();
        Theme.install();
        SwingUtilities.invokeLater(() -> new screens.admin.AdminLoginScreen().setVisible(true));
    }
}
