package screens.kiosk;

import com.formdev.flatlaf.FlatClientProperties;
import db.Database;
import model.Account;
import model.Booking;
import utils.Posters;
import utils.Pricing;
import utils.Theme;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Home / Dashboard screen with a fanned 3-poster showcase from assets/posters.
 * Requires FlatLaf (com.formdev:flatlaf) and Java 17+.
 */
public class HomeScreen extends JFrame {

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
                "background: " + Theme.ACCENT + "; foreground: #FFFFFF; font: bold +2; margin: 14,12,14,12");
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
        Theme.fullscreen(this);
    }

    private JPanel buildRoot() {
        var card = new JPanel(new GridBagLayout());
        var g = new GridBagConstraints();
        g.gridx = 0;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.anchor = GridBagConstraints.WEST;

        var brand = new JLabel("LUMEN CINEMA");
        brand.putClientProperty(FlatClientProperties.STYLE, "foreground: " + Theme.ACCENT + "; font: bold +2");

        String greeting = currentUser != null ? "Hi, " + currentUser.firstName() : "Hi, Guest";
        String sub = "What would you like to do today?";

        var hi = new JLabel(greeting);
        hi.putClientProperty(FlatClientProperties.STYLE, "font: bold +18");

        addRow(card, g, brand, 0);
        addRow(card, g, hi, 10);
        addRow(card, g, Theme.muted(sub), 4);
        addRow(card, g, buyTickets, 40);
        addRow(card, g, myBookings, 12);
        addRow(card, g, logOut, 12);

        card.setPreferredSize(new Dimension(340, card.getPreferredSize().height));

        var leftWrap = new JPanel(new GridBagLayout());
        leftWrap.setOpaque(false);
        leftWrap.add(card);

        var showcase = new PosterShowcase(Posters.pickRandom(3));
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
            sb.append(String.format("%s | %s (%s %s) | Seats: %s | %s | %s%n",
                    b.code(), b.movieTitle(), b.showDate(), b.showTime(),
                    b.seats(), Pricing.money(b.total()), b.status()));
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
        Theme.install();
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
                g.fillRoundRect(x - i, y - i + 12, w + 2 * i, h + 2 * i, Theme.ARC + i, Theme.ARC + i);
            }

            BufferedImage img = scaledPoster(idx, w, h);
            if (img == null) {
                g.setColor(new Color(0x2D2D3A));
                g.fillRoundRect(x, y, w, h, Theme.ARC, Theme.ARC);
            } else {
                g.setClip(new RoundRectangle2D.Float(x, y, w, h, Theme.ARC, Theme.ARC));
                g.drawImage(img, x, y, null);
                g.setClip(null);
            }
            g.setColor(new Color(255, 255, 255, 45));
            g.drawRoundRect(x, y, w - 1, h - 1, Theme.ARC, Theme.ARC);
        }

        private BufferedImage scaledPoster(int idx, int w, int h) {
            if (idx >= images.size())
                return null;
            if (cache[idx] == null || cacheW[idx] != w || cacheH[idx] != h) {
                cache[idx] = Posters.cover(images.get(idx), w, h);
                cacheW[idx] = w;
                cacheH[idx] = h;
            }
            return cache[idx];
        }
    }
}