import db.Database;
import screens.kiosk.LoginScreen;

import javax.swing.SwingUtilities;

/**
 * Entry point for the Lumen Cinema Kiosk application.
 */
public class KioskMain {
    public static void main(String[] args) {
        Database.init();
        LoginScreen.installTheme();
        SwingUtilities.invokeLater(() -> new LoginScreen().setVisible(true));
    }
}
