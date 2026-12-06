import db.Database;
import utils.Theme;

import javax.swing.SwingUtilities;

/**
 * Entry point for the Lumen Cinema Kiosk application.
 */
public class KioskMain {
    public static void main(String[] args) {
        Database.init();
        Theme.install();
        SwingUtilities.invokeLater(() -> new screens.kiosk.LoginScreen().setVisible(true));
    }
}
