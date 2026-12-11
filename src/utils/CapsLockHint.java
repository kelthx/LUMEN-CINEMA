package utils;

import javax.swing.*;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;

/**
 * Windows login style warning: shows "Caps Lock is on" below a password field
 * while that field has focus and Caps Lock is active.
 *
 * The label keeps its height while hidden, so the layout does not shift.
 */
public class CapsLockHint extends JLabel {

    private static final String MESSAGE = "Caps Lock is on";
    private static final String BLANK = " ";

    public CapsLockHint(JPasswordField field) {
        super(BLANK);
        setHorizontalAlignment(SwingConstants.CENTER);

        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                update(true);
            }

            @Override
            public void focusLost(FocusEvent e) {
                update(false);
            }
        });

        field.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                update(true);
            }

            @Override
            public void keyReleased(KeyEvent e) {
                update(true);
            }
        });
    }

    private void update(boolean focused) {
        setText(focused && isCapsLockOn() ? MESSAGE : BLANK);
    }

    private static boolean isCapsLockOn() {
        try {
            return Toolkit.getDefaultToolkit().getLockingKeyState(KeyEvent.VK_CAPS_LOCK);
        } catch (UnsupportedOperationException e) {
            return false;
        }
    }
}