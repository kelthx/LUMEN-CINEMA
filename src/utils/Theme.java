package utils;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.*;
import java.util.Map;

/**
 * Shared look for every screen. Change a value here and the whole app follows.
 */
public final class Theme {

    public static final String ACCENT = "#FF9000"; // accent highlight
    public static final String BACKGROUND = "#000000"; // dark mode background (FlatDarkLaf default: #3C3F41)

    public static final String TEXT = "#FFFFFF"; // primary text (FlatDarkLaf default)
    public static final String TEXT_MUTED = "#A3A3A3"; // secondary / muted text (FlatDarkLaf default)

    public static final int ARC = 12; // corner radius
    public static final int FIELD_PAD = 10; // vertical padding in inputs/buttons

    public static final String ERROR = "#F87171"; // red
    public static final String SUCCESS = "#4ADE80"; // green

    private Theme() {
    }

    public static void install() {
        FlatLaf.setGlobalExtraDefaults(Map.of(
                "@accentColor", ACCENT,
                "@background", BACKGROUND,
                "@foreground", TEXT,
                "@disabledForeground", TEXT_MUTED));
        FlatDarkLaf.setup();
        UIManager.put("Component.arc", ARC);
        UIManager.put("Button.arc", ARC);
        UIManager.put("TextComponent.arc", ARC);
        UIManager.put("Component.focusWidth", 1);
        // Show/hide password button inside every password field
        UIManager.put("PasswordField.showRevealButton", true);
        // Built-in icon is replaced by the CapsLockHint text below the field
        UIManager.put("PasswordField.showCapsLock", false);
    }

    public static JLabel title(String text) {
        var l = new JLabel(text);
        l.putClientProperty(FlatClientProperties.STYLE, "font: bold +10");
        return l;
    }

    public static JLabel muted(String text) {
        var l = new JLabel(text);
        l.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");
        return l;
    }

    public static <T extends JComponent> T padded(T c) {
        c.putClientProperty(FlatClientProperties.STYLE, "margin: " + FIELD_PAD + ",12," + FIELD_PAD + ",12");
        return c;
    }

    public static JButton primary(String text) {
        var b = new JButton(text);
        b.putClientProperty(FlatClientProperties.STYLE,
                "background: " + ACCENT + "; foreground: #FFFFFF; margin: " + FIELD_PAD + ",16," + FIELD_PAD + ",16");
        return b;
    }

    public static void fullscreen(JFrame frame) {
        frame.setExtendedState(frame.getExtendedState() | JFrame.MAXIMIZED_BOTH);
    }
}