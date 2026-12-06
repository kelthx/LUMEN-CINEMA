package screens.kiosk;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import db.Database;
import model.Account;
import model.Booking;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Home / Dashboard screen with a fanned 3-poster showcase from assets/posters.
 * Requires FlatLaf (com.formdev:flatlaf) and Java 17+.
 */
public class HomeScreen extends JFrame {

    // ---- Shared style: copy this block into every screen -------------------
    static final String ACCENT = "#6366F1"; // indigo
    static final int ARC = 12; // corner radius
    static final int FIELD_PAD = 10; // vertical padding in inputs

    public static void installTheme() {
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

    private final Account currentUser;
    private final JButton buyTickets = new JButton("Buy Tickets");
    private final JButton myBookings = new JButton("My Bookings");
    private final JButton logOut = new JButton("Log Out");

    public HomeScreen() {
        this(Database.getDefaultAccountByRole(Database.ROLE_USER));
    }

    public HomeScreen(Account currentUser) {
        super("Lumen Cinema");
        this.currentUser = currentUser;
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        buyTickets.putClientProperty(FlatClientProperties.STYLE,
                "background: " + ACCENT + "; foreground: #FFFFFF; font: bold +2; margin: 14,12,14,12");
        myBookings.putClientProperty(FlatClientProperties.STYLE, "font: +1; margin: 14,12,14,12");
        logOut.putClientProperty(FlatClientProperties.STYLE, "font: +1; margin: 14,12,14,12");

        buyTickets.addActionListener(e -> onBuyTickets());
        myBookings.addActionListener(e -> onMyBookings());
        logOut.addActionListener(e -> onLogOut());
        getRootPane().setDefaultButton(buyTickets);

        setContentPane(buildRoot());
        setSize(1280, 720);
        setMinimumSize(new Dimension(1000, 560));
        setLocationRelativeTo(null);
    }

    private JPanel buildRoot() {
        var card = new JPanel(new GridBagLayout());
        var g = new GridBagConstraints();
        g.gridx = 0;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.anchor = GridBagConstraints.WEST;

        var brand = new JLabel("LUMEN CINEMA");
        brand.putClientProperty(FlatClientProperties.STYLE, "foreground: " + ACCENT + "; font: bold +2");

        String greeting = currentUser != null ? "Hi, " + currentUser.firstName() : "Hi, Guest";
        String sub = currentUser != null
                ? currentUser.serialNo() + " \u00B7 What would you like to do today?"
                : "What would you like to do today?";

        var hi = new JLabel(greeting);
        hi.putClientProperty(FlatClientProperties.STYLE, "font: bold +18");

        addRow(card, g, brand, 0);
        addRow(card, g, hi, 10);
        addRow(card, g, muted(sub), 4);
        addRow(card, g, buyTickets, 40);
        addRow(card, g, myBookings, 12);
        addRow(card, g, logOut, 12);

        card.setPreferredSize(new Dimension(340, card.getPreferredSize().height));

        var leftWrap = new JPanel(new GridBagLayout());
        leftWrap.setOpaque(false);
        leftWrap.add(card);

        var showcase = new PosterShowcase(pickPosters(3));
        showcase.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        showcase.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                onBuyTickets();
            }
        });

        var root = new JPanel(new BorderLayout(40, 0));
        root.setBorder(new EmptyBorder(32, 48, 32, 48));
        root.add(leftWrap, BorderLayout.WEST);
        root.add(showcase, BorderLayout.CENTER);
        return root;
    }

    /**
     * Picks random readable images from the posters folder (unreadable formats are
     * skipped).
     */
    private static List<BufferedImage> pickPosters(int count) {
        File dir = null;
        for (String path : new String[] { "src/assets/posters", "bin/assets/posters", "assets/posters" }) {
            File f = new File(path);
            if (f.isDirectory()) {
                dir = f;
                break;
            }
        }
        if (dir == null)
            return List.of();

        File[] listed = dir.listFiles(File::isFile);
        if (listed == null)
            return List.of();

        List<File> pool = new ArrayList<>(List.of(listed));
        Collections.shuffle(pool);

        List<BufferedImage> out = new ArrayList<>();
        for (File f : pool) {
            if (out.size() == count)
                break;
            try {
                BufferedImage img = ImageIO.read(f);
                if (img != null)
                    out.add(img);
            } catch (IOException ignored) {
                // skip unreadable file
            }
        }
        return out;
    }

    private static void addRow(JPanel p, GridBagConstraints g, JComponent c, int topGap) {
        g.insets = new Insets(topGap, 0, 0, 0);
        p.add(c, g);
    }

    private void onBuyTickets() {
        new MovieSelectionScreen(currentUser).setVisible(true);
        dispose();
    }

    private void onMyBookings() {
        if (currentUser == null) {
            JOptionPane.showMessageDialog(this, "No active user session.", "My Bookings",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        List<Booking> bookings = Database.getBookingsByAccount(currentUser.id());
        if (bookings.isEmpty()) {
            JOptionPane.showMessageDialog(this, "You have no bookings yet.", "My Bookings",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        var sb = new StringBuilder();
        for (Booking b : bookings) {
            sb.append(String.format("%s | %s (%s %s) | Seats: %s | \u20B1%.2f | %s%n",
                    b.code(), b.movieTitle(), b.showDate(), b.showTime(),
                    b.seats(), b.total(), b.status()));
        }
        var area = new JTextArea(sb.toString(), 8, 46);
        area.setEditable(false);
        JOptionPane.showMessageDialog(this, new JScrollPane(area), "My Bookings", JOptionPane.PLAIN_MESSAGE);
    }

    private void onLogOut() {
        new LoginScreen().setVisible(true);
        dispose();
    }

    public static void main(String[] args) {
        Database.init();
        installTheme();
        SwingUtilities.invokeLater(() -> new HomeScreen().setVisible(true));
    }

    // ======================= Poster showcase ================================

    /**
     * Three overlapping 2:3 posters (center in front) over a soft accent glow.
     * Scales with the window.
     */
    private static class PosterShowcase extends JPanel {

        private final List<BufferedImage> images;
        private final BufferedImage[] cache = new BufferedImage[3];
        private final int[] cacheW = new int[3];
        private final int[] cacheH = new int[3];

        PosterShowcase(List<BufferedImage> images) {
            this.images = images;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            var g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();

            // soft accent glow behind the posters
            float radius = Math.max(w, h) * 0.55f;
            g.setPaint(new RadialGradientPaint(w / 2f, h / 2f, radius, new float[] { 0f, 1f },
                    new Color[] { new Color(99, 102, 241, 70), new Color(99, 102, 241, 0) }));
            g.fillRect(0, 0, w, h);

            // center poster sets the scale; sides are smaller and tucked behind it
            int ch = Math.max(60, (int) Math.min(h * 0.86, w / 1.49));
            int cw = ch * 2 / 3;
            int sh = (int) (ch * 0.82);
            int sw = sh * 2 / 3;
            int overlap = sw / 4;
            int cx = (w - cw) / 2;
            int cy = (h - ch) / 2;
            int sy = (h - sh) / 2;

            drawPoster(g, 1, cx - sw + overlap, sy, sw, sh); // left
            drawPoster(g, 2, cx + cw - overlap, sy, sw, sh); // right
            drawPoster(g, 0, cx, cy, cw, ch); // center, in front
            g.dispose();
        }

        private void drawPoster(Graphics2D g, int idx, int x, int y, int w, int h) {
            for (int i = 1; i <= 8; i++) { // cheap soft shadow
                g.setColor(new Color(0, 0, 0, 14));
                g.fillRoundRect(x - i, y - i + 12, w + 2 * i, h + 2 * i, ARC + i, ARC + i);
            }

            BufferedImage img = scaledPoster(idx, w, h);
            if (img == null) {
                g.setColor(new Color(0x2D2D3A));
                g.fillRoundRect(x, y, w, h, ARC, ARC);
            } else {
                g.setClip(new RoundRectangle2D.Float(x, y, w, h, ARC, ARC));
                g.drawImage(img, x, y, null);
                g.setClip(null);
            }
            g.setColor(new Color(255, 255, 255, 45));
            g.drawRoundRect(x, y, w - 1, h - 1, ARC, ARC);
        }

        private BufferedImage scaledPoster(int idx, int w, int h) {
            if (idx >= images.size())
                return null;
            if (cache[idx] == null || cacheW[idx] != w || cacheH[idx] != h) {
                cache[idx] = cover(images.get(idx), w, h);
                cacheW[idx] = w;
                cacheH[idx] = h;
            }
            return cache[idx];
        }

        /**
         * Center-crops to the target ratio, then downscales in halving steps for a
         * clean result.
         */
        private static BufferedImage cover(BufferedImage src, int w, int h) {
            double target = (double) w / h;
            int sw = src.getWidth(), sh = src.getHeight();
            int cw = sw, ch = sh;
            if ((double) sw / sh > target)
                cw = (int) Math.round(sh * target);
            else
                ch = (int) Math.round(sw / target);

            BufferedImage cur = src.getSubimage((sw - cw) / 2, (sh - ch) / 2, cw, ch);
            while (cur.getWidth() / 2 >= w && cur.getHeight() / 2 >= h) {
                cur = resize(cur, cur.getWidth() / 2, cur.getHeight() / 2);
            }
            return resize(cur, w, h);
        }

        private static BufferedImage resize(BufferedImage src, int w, int h) {
            var out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            var g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, w, h, null);
            g.dispose();
            return out;
        }
    }
}