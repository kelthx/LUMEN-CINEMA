package screens.admin;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatLineBorder;
import db.Database;
import db.MovieCatalog;
import model.CatalogMovie;
import model.Movie;
import utils.Posters;
import utils.Pricing;
import utils.Theme;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.QuadCurve2D;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Add / Edit Schedule dialog with a poster preview of the selected movie, plus
 * the Manage Seats dialog opened from it.
 */
final class ScheduleDialog {

    // The poster grows with the screen, between these heights (2:3 aspect ratio)
    private static final int POSTER_MIN_H = 360;
    private static final int POSTER_MAX_H = 630;
    private static final int SCREEN_MARGIN = 180; // room for title bar and buttons

    private static final int FORM_W = 500;

    private static final DateTimeFormatter TIME_INPUT = DateTimeFormatter.ofPattern("H:mm");
    private static final DateTimeFormatter TIME_OUT = DateTimeFormatter.ofPattern("HH:mm");

    // ---- Format -> Hall mapping ---------------------------------------------
    private static final String[] HALLS_REGULAR = { "Cinema 1", "Cinema 2", "Cinema 3", "Cinema 4" };
    private static final String[] HALLS_LSF = { "Cinema 5" };
    private static final String[] HALLS_DC = { "Director's Club 1 (Cinema 7)", "Director's Club 2 (Cinema 8)" };
    private static final String[] FORMATS = { "Regular", "Large Screen Format", "Director's Club" };

    private ScheduleDialog() {
    }

    /**
     * Shows the dialog to add a schedule ({@code existing == null}) or edit one.
     *
     * @return true if a schedule was saved
     */
    static boolean show(JFrame owner, Movie existing) {
        boolean editing = existing != null;
        String dialogTitle = editing ? "Edit Schedule" : "Add Schedule";

        List<CatalogMovie> registered = MovieCatalog.getAll();
        if (registered.isEmpty()) {
            JOptionPane.showMessageDialog(owner, "Register a movie first in the Movies page.",
                    dialogTitle, JOptionPane.INFORMATION_MESSAGE);
            return false;
        }

        var movieBox = new JComboBox<>(registered.toArray(new CatalogMovie[0]));

        var format = new JComboBox<>(FORMATS);
        var hall = new JComboBox<>(HALLS_REGULAR);

        format.addActionListener(e -> {
            hall.removeAllItems();
            String[] options = switch (format.getSelectedIndex()) {
                case 1 -> HALLS_LSF;
                case 2 -> HALLS_DC;
                default -> HALLS_REGULAR;
            };
            for (var h : options) hall.addItem(h);
        });

        var date = Theme.padded(new JTextField());
        date.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT,
                "YYYY-MM-DD  (optional \u2014 leave blank for Coming Soon)");

        var time = Theme.padded(new JTextField());
        time.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "HH:mm  (optional)");

        var openDate = Theme.padded(new JTextField());
        openDate.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "YYYY-MM-DD (default today)");

        var openTime = Theme.padded(new JTextField());
        openTime.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "HH:mm  (e.g. 12:00)");

        var price = Theme.padded(new JTextField());
        price.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "0.00");

        Set<String> takenSeats = editing ? Database.getTakenSeats(existing.id()) : Set.of();
        Set<String> stagedBlockedSeats = editing
                ? new HashSet<>(Database.getBlockedSeats(existing.id()))
                : new HashSet<>();
        var seatsSummaryLabel = Theme.muted("");
        Runnable syncSeatsSummary = () -> {
            if (stagedBlockedSeats.isEmpty()) {
                seatsSummaryLabel.setText("Blocked seats: None");
            } else {
                List<String> sorted = new ArrayList<>(stagedBlockedSeats);
                sorted.sort(SEAT_SORT);
                seatsSummaryLabel.setText("Blocked (" + sorted.size() + "): " + String.join(", ", sorted));
            }
        };

        if (editing) {
            int catalogId = MovieCatalog.idForSchedule(existing.id());
            for (CatalogMovie m : registered) {
                if (m.id() == catalogId) movieBox.setSelectedItem(m);
            }
            // Customers already booked this movie, so it cannot be swapped
            movieBox.setEnabled(takenSeats.isEmpty());
            format.setSelectedItem(existing.format());
            hall.setSelectedItem(existing.hall());
            date.setText(existing.showDate());
            time.setText(existing.showTime());
            openDate.setText(existing.openDate());
            openTime.setText(existing.openTime());
            if (existing.price() > 0) {
                price.setText(String.format("%.2f", existing.price()));
            }
            syncSeatsSummary.run();
        }

        // ---- Poster preview ---
        int screenH = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds().height;
        int posterH = Math.max(POSTER_MIN_H, Math.min(POSTER_MAX_H, screenH - SCREEN_MARGIN));
        int posterW = posterH * 2 / 3;

        var posterPreview = new JLabel("", SwingConstants.CENTER);
        posterPreview.setPreferredSize(new Dimension(posterW + 2, posterH + 2));
        posterPreview.setBorder(new FlatLineBorder(new Insets(1, 1, 1, 1),
                UIManager.getColor("Component.borderColor"), 1, Theme.ARC));

        Runnable syncPoster = () -> {
            CatalogMovie selected = (CatalogMovie) movieBox.getSelectedItem();
            ImageIcon icon = selected == null ? null
                    : Posters.loadPosterIcon(selected.posterPath(), posterW, posterH);
            posterPreview.setIcon(icon);
            posterPreview.setText(icon == null ? "No poster" : "");
        };
        movieBox.addActionListener(e -> syncPoster.run());
        syncPoster.run();

        var posterColumn = new JPanel(new BorderLayout());
        posterColumn.add(posterPreview, BorderLayout.NORTH);

        // ---- Layout ---
        var form = new JPanel(new GridBagLayout());
        var g = new GridBagConstraints();
        g.gridx = 0;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.anchor = GridBagConstraints.WEST;

        AdminPanel.addRow(form, g, Theme.muted("Movie"), 0);
        AdminPanel.addRow(form, g, movieBox, 6);

        AdminPanel.addRow(form, g, AdminPanel.pair(Theme.muted("Format"), Theme.muted("Hall")), 12);
        AdminPanel.addRow(form, g, AdminPanel.pair(format, hall), 6);

        AdminPanel.addRow(form, g, Theme.muted("Show Date"), 12);
        AdminPanel.addRow(form, g, date, 6);

        AdminPanel.addRow(form, g, Theme.muted("Show Time"), 10);
        AdminPanel.addRow(form, g, time, 6);

        AdminPanel.addRow(form, g,
                AdminPanel.pair(Theme.muted("Open Date (optional)"), Theme.muted("Open Time (optional)")), 12);
        AdminPanel.addRow(form, g, AdminPanel.pair(openDate, openTime), 6);

        AdminPanel.addRow(form, g, Theme.muted("Price (" + Pricing.PESO + ")"), 12);
        AdminPanel.addRow(form, g, price, 6);

        if (editing) {
            var manageSeatsBtn = Theme.padded(new JButton("Manage Seats\u2026"));
            manageSeatsBtn.addActionListener(e -> {
                showManageSeatsDialog(
                        SwingUtilities.getWindowAncestor(form),
                        String.valueOf(movieBox.getSelectedItem()),
                        (String) format.getSelectedItem(),
                        (String) hall.getSelectedItem(),
                        takenSeats,
                        stagedBlockedSeats
                );
                syncSeatsSummary.run();
            });
            AdminPanel.addRow(form, g, Theme.muted("Seat Management"), 12);
            AdminPanel.addRow(form, g, manageSeatsBtn, 6);
            AdminPanel.addRow(form, g, seatsSummaryLabel, 4);
        }

        form.setPreferredSize(new Dimension(FORM_W, form.getPreferredSize().height));
        var formTop = new JPanel(new BorderLayout()); // keeps the form aligned with the poster's top
        formTop.add(form, BorderLayout.NORTH);
        var formScroll = new JScrollPane(formTop);
        formScroll.setBorder(null);
        formScroll.getVerticalScrollBar().setUnitIncrement(16);
        formScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        formScroll.setPreferredSize(new Dimension(FORM_W + 20, posterH + 2));

        var root = new JPanel(new BorderLayout(24, 0));
        root.add(posterColumn, BorderLayout.WEST);
        root.add(formScroll, BorderLayout.CENTER);

        String submitLabel = editing ? "Save Changes" : "Add Schedule";

        while (true) {
            int choice = JOptionPane.showOptionDialog(owner, root, dialogTitle,
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null,
                    new String[]{submitLabel, "Cancel"}, submitLabel);
            if (choice != 0) return false;

            String dateText = date.getText().trim();
            String timeText = time.getText().trim();
            boolean hasDate = !dateText.isEmpty();
            boolean hasTime = !timeText.isEmpty();
            if (hasDate != hasTime) {
                warn(owner, dialogTitle,
                        "Provide both Show Date and Show Time, or leave both blank for Coming Soon.");
                continue;
            }

            boolean isComingSoon = !hasDate;
            String normalizedTime = "";
            if (!isComingSoon) {
                try {
                    LocalDate.parse(dateText);
                } catch (DateTimeParseException ex) {
                    warn(owner, dialogTitle, "Show Date must be in YYYY-MM-DD format.");
                    continue;
                }
                try {
                    normalizedTime = LocalTime.parse(timeText, TIME_INPUT).format(TIME_OUT);
                } catch (DateTimeParseException ex) {
                    warn(owner, dialogTitle, "Show Time must be in HH:mm format (e.g. 14:30).");
                    continue;
                }
            }

            String openDateText = openDate.getText().trim();
            String openTimeText = openTime.getText().trim();
            boolean hasOpenDate = !openDateText.isEmpty();
            boolean hasOpenTime = !openTimeText.isEmpty();
            String normalizedOpenDate = "";
            String normalizedOpenTime = "";
            if (hasOpenDate || hasOpenTime) {
                if (isComingSoon) {
                    warn(owner, dialogTitle,
                            "Set Show Date and Show Time before scheduling a Ticket Open time.");
                    continue;
                }
                try {
                    normalizedOpenDate = hasOpenDate
                            ? LocalDate.parse(openDateText).toString()
                            : LocalDate.now().toString();
                } catch (DateTimeParseException ex) {
                    warn(owner, dialogTitle, "Open Date must be in YYYY-MM-DD format.");
                    continue;
                }
                try {
                    normalizedOpenTime = hasOpenTime
                            ? LocalTime.parse(openTimeText, TIME_INPUT).format(TIME_OUT)
                            : "00:00";
                } catch (DateTimeParseException ex) {
                    warn(owner, dialogTitle, "Open Time must be in HH:mm format (e.g. 12:00).");
                    continue;
                }
            }

            double parsedPrice = 0;
            String priceText = price.getText().trim();
            if (!priceText.isEmpty()) {
                try {
                    parsedPrice = Double.parseDouble(priceText);
                    if (parsedPrice < 0) throw new NumberFormatException();
                } catch (NumberFormatException ex) {
                    warn(owner, dialogTitle, "Enter a valid non-negative price.");
                    continue;
                }
            } else if (!isComingSoon) {
                warn(owner, dialogTitle, "Enter a ticket price for a scheduled movie.");
                continue;
            }

            CatalogMovie chosen = (CatalogMovie) movieBox.getSelectedItem();
            String selectedFormat = (String) format.getSelectedItem();
            String selectedHall = (String) hall.getSelectedItem();

            int scheduleId;
            if (editing) {
                scheduleId = existing.id();
                Database.updateMovie(scheduleId, chosen.title(), chosen.description(), chosen.posterPath(),
                        selectedFormat, selectedHall, dateText, normalizedTime, parsedPrice, isComingSoon,
                        normalizedOpenDate, normalizedOpenTime);
                Database.updateBlockedSeats(scheduleId, stagedBlockedSeats);
            } else {
                scheduleId = Database.addMovie(chosen.title(), chosen.description(), chosen.posterPath(),
                        selectedFormat, selectedHall, dateText, normalizedTime, parsedPrice, isComingSoon,
                        normalizedOpenDate, normalizedOpenTime).id();
            }
            MovieCatalog.linkSchedule(scheduleId, chosen.id());
            return true;
        }
    }

    private static void warn(Component owner, String title, String message) {
        JOptionPane.showMessageDialog(owner, message, title, JOptionPane.WARNING_MESSAGE);
    }

    // ======================= Manage Seats ==================================

    private static void showManageSeatsDialog(
            Window owner,
            String movieTitle,
            String movieFormat,
            String movieHall,
            Set<String> takenSeats,
            Set<String> targetBlockedSeats
    ) {
        Set<String> blockedSeats = new HashSet<>(targetBlockedSeats);
        boolean directorsClub = "Director's Club".equalsIgnoreCase(movieFormat);
        int rowCount = directorsClub ? 5 : 8;
        int colsPerRow = directorsClub ? 8 : 14;
        int aisleAfter = colsPerRow / 2;

        var dialog = new JDialog(owner, "Manage Seats \u2014 " + movieTitle,
                Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);

        var headerLeft = new JPanel();
        headerLeft.setLayout(new BoxLayout(headerLeft, BoxLayout.Y_AXIS));
        headerLeft.setOpaque(false);
        var heading = Theme.title(movieTitle);
        var info = Theme.muted(movieFormat + " \u00B7 " + movieHall
                + " \u2014 Click seats to block or unblock (damaged / maintenance)");
        var countLabel = new JLabel();
        countLabel.putClientProperty(FlatClientProperties.STYLE, "foreground: " + Theme.ERROR + "; font: bold");
        for (var c : new JComponent[] { heading, info, countLabel }) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            headerLeft.add(c);
            headerLeft.add(Box.createVerticalStrut(3));
        }
        var header = new JPanel(new BorderLayout());
        header.setBorder(new EmptyBorder(16, 22, 12, 22));
        header.add(headerLeft, BorderLayout.CENTER);
        var headerWrap = new JPanel(new BorderLayout());
        headerWrap.add(header, BorderLayout.CENTER);
        headerWrap.add(new JSeparator(), BorderLayout.SOUTH);

        List<AdminSeatButton> allTiles = new ArrayList<>();
        Runnable syncCount = () -> {
            if (blockedSeats.isEmpty()) {
                countLabel.setText("Blocked seats: None");
            } else {
                List<String> sorted = new ArrayList<>(blockedSeats);
                sorted.sort(SEAT_SORT);
                countLabel.setText("Blocked seats (" + sorted.size() + "): " + String.join(", ", sorted));
            }
        };

        boolean spacious = colsPerRow <= 8;
        int seatW = spacious ? 44 : 34;
        int seatH = spacious ? 38 : 32;
        int gapX = spacious ? 10 : 6;
        int gapY = spacious ? 9 : 6;
        int aisleW = spacious ? 26 : 20;

        var rowsPanel = new JPanel();
        rowsPanel.setLayout(new BoxLayout(rowsPanel, BoxLayout.Y_AXIS));
        rowsPanel.setOpaque(false);

        for (int r = 0; r < rowCount; r++) {
            char rowChar = (char) ('A' + r);
            var rowPanel = new JPanel();
            rowPanel.setLayout(new BoxLayout(rowPanel, BoxLayout.X_AXIS));
            rowPanel.setOpaque(false);
            rowPanel.setAlignmentX(Component.CENTER_ALIGNMENT);

            rowPanel.add(seatRowLabel(rowChar));
            rowPanel.add(Box.createHorizontalStrut(12));

            for (int c = 1; c <= colsPerRow; c++) {
                String code = rowChar + String.valueOf(c);
                boolean taken = takenSeats.contains(code);
                boolean blocked = !taken && blockedSeats.contains(code);
                var btn = new AdminSeatButton(code, String.valueOf(c), taken, blocked, seatW, seatH);
                if (!taken) {
                    btn.addActionListener(e -> {
                        if (blockedSeats.contains(code)) {
                            blockedSeats.remove(code);
                            btn.setBlockedSeat(false);
                        } else {
                            blockedSeats.add(code);
                            btn.setBlockedSeat(true);
                        }
                        syncCount.run();
                    });
                }
                allTiles.add(btn);
                rowPanel.add(btn);
                if (c == aisleAfter) {
                    rowPanel.add(Box.createHorizontalStrut(aisleW));
                } else if (c < colsPerRow) {
                    rowPanel.add(Box.createHorizontalStrut(gapX));
                }
            }

            rowPanel.add(Box.createHorizontalStrut(12));
            rowPanel.add(seatRowLabel(rowChar));
            rowsPanel.add(rowPanel);
            if (r < rowCount - 1) rowsPanel.add(Box.createVerticalStrut(gapY));
        }

        var stage = new JPanel();
        stage.setLayout(new BoxLayout(stage, BoxLayout.Y_AXIS));
        stage.setBorder(new EmptyBorder(16, 20, 16, 20));
        var arc = new AdminScreenArc();
        arc.setAlignmentX(Component.CENTER_ALIGNMENT);
        rowsPanel.setAlignmentX(Component.CENTER_ALIGNMENT);
        var legend = buildManageSeatsLegend();
        legend.setAlignmentX(Component.CENTER_ALIGNMENT);
        stage.add(arc);
        stage.add(Box.createVerticalStrut(16));
        stage.add(rowsPanel);
        stage.add(Box.createVerticalStrut(18));
        stage.add(legend);

        var clearAll = Theme.padded(new JButton("Unblock All"));
        clearAll.addActionListener(e -> {
            blockedSeats.clear();
            for (AdminSeatButton tile : allTiles) tile.setBlockedSeat(false);
            syncCount.run();
        });

        var cancel = Theme.padded(new JButton("Cancel"));
        cancel.addActionListener(e -> dialog.dispose());

        var save = Theme.primary("Save Seats");
        save.addActionListener(e -> {
            targetBlockedSeats.clear();
            targetBlockedSeats.addAll(blockedSeats);
            dialog.dispose();
        });

        var footBar = new JPanel(new BorderLayout());
        footBar.setBorder(new EmptyBorder(12, 22, 14, 22));
        footBar.add(clearAll, BorderLayout.WEST);
        footBar.add(AdminPanel.row(10, cancel, save), BorderLayout.EAST);
        var footWrap = new JPanel(new BorderLayout());
        footWrap.add(new JSeparator(), BorderLayout.NORTH);
        footWrap.add(footBar, BorderLayout.CENTER);

        var root = new JPanel(new BorderLayout());
        root.add(headerWrap, BorderLayout.NORTH);
        root.add(new JScrollPane(stage), BorderLayout.CENTER);
        root.add(footWrap, BorderLayout.SOUTH);

        syncCount.run();
        dialog.setContentPane(root);
        dialog.setSize(760, 560);
        dialog.setMinimumSize(new Dimension(640, 480));
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    private static JLabel seatRowLabel(char letter) {
        var l = Theme.muted(String.valueOf(letter));
        l.setHorizontalAlignment(SwingConstants.CENTER);
        var dim = new Dimension(18, 22);
        l.setPreferredSize(dim);
        l.setMinimumSize(dim);
        l.setMaximumSize(dim);
        l.putClientProperty(FlatClientProperties.STYLE,
                "foreground: $Label.disabledForeground; font: bold -1");
        return l;
    }

    private static JPanel buildManageSeatsLegend() {
        var legend = new JPanel(new FlowLayout(FlowLayout.CENTER, 22, 0));
        legend.setOpaque(false);
        legend.add(seatLegendChip(new Color(0x28, 0x28, 0x38), new Color(0x3D, 0x3D, 0x52), false, "Available"));
        legend.add(seatLegendChip(new Color(0xEF, 0x44, 0x44), new Color(0xEF, 0x44, 0x44), false, "Blocked"));
        legend.add(seatLegendChip(new Color(0x18, 0x18, 0x22), new Color(0x25, 0x25, 0x33), true, "Taken"));
        return legend;
    }

    private static JPanel seatLegendChip(Color fill, Color border, boolean slash, String text) {
        var swatch = new JComponent() {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(14, 14);
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth(), h = getHeight();
                g2.setColor(fill);
                g2.fillRoundRect(0, 0, w, h, 5, 5);
                g2.setColor(border);
                g2.drawRoundRect(0, 0, w - 1, h - 1, 5, 5);
                if (slash) {
                    g2.setColor(new Color(0x3E, 0x3E, 0x52));
                    g2.drawLine(3, 3, w - 4, h - 4);
                }
                g2.dispose();
            }
        };
        var label = Theme.muted(text);
        label.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground; font: -1");
        var p = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0));
        p.setOpaque(false);
        p.add(swatch);
        p.add(label);
        return p;
    }

    private static final Comparator<String> SEAT_SORT = (a, b) -> {
        int r = Character.compare(a.charAt(0), b.charAt(0));
        if (r != 0) return r;
        int ca = 0, cb = 0;
        try { ca = Integer.parseInt(a.substring(1)); } catch (NumberFormatException ignored) {}
        try { cb = Integer.parseInt(b.substring(1)); } catch (NumberFormatException ignored) {}
        return Integer.compare(ca, cb);
    };

    private static final class AdminScreenArc extends JComponent {
        AdminScreenArc() {
            setOpaque(false);
            setPreferredSize(new Dimension(520, 38));
            setMaximumSize(new Dimension(640, 38));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int padX = Math.max(24, w / 12);
            g2.setPaint(new GradientPaint(padX, 14, new Color(0x63, 0x66, 0xF1, 35),
                    w / 2f, 8, new Color(0xA5, 0xB4, 0xFC, 235), true));
            g2.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new QuadCurve2D.Float(padX, 14, w / 2f, 2, w - padX, 14));
            g2.setFont(getFont().deriveFont(Font.BOLD, 10.5f));
            Color c = UIManager.getColor("Label.disabledForeground");
            g2.setColor(c != null ? c : new Color(0x8E, 0x8E, 0xA0));
            String cap = "S C R E E N";
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(cap, (w - fm.stringWidth(cap)) / 2, 32);
            g2.dispose();
        }
    }

    private static final class AdminSeatButton extends JButton {
        private final String colText;
        private final boolean taken;
        private boolean blocked;

        AdminSeatButton(String seatCode, String colText, boolean taken, boolean blocked, int width, int height) {
            super(colText);
            this.colText = colText;
            this.taken = taken;
            this.blocked = blocked;
            var dim = new Dimension(width, height);
            setPreferredSize(dim);
            setMinimumSize(dim);
            setMaximumSize(dim);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setFocusable(!taken);
            setEnabled(!taken);
            setRolloverEnabled(!taken);
            setCursor(taken ? Cursor.getDefaultCursor() : Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setFont(getFont().deriveFont(Font.BOLD, 11.5f));
            setToolTipText("Seat " + seatCode + " \u2014 " + (taken ? "Booked by customer" : (blocked ? "Blocked" : "Available")));
        }

        void setBlockedSeat(boolean blocked) {
            if (taken || this.blocked == blocked) return;
            this.blocked = blocked;
            String base = getToolTipText();
            int idx = base.indexOf(" \u2014 ");
            String prefix = idx >= 0 ? base.substring(0, idx) : base;
            setToolTipText(prefix + " \u2014 " + (blocked ? "Blocked" : "Available"));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight(), arc = 8;

            if (taken) {
                g2.setColor(new Color(0x18, 0x18, 0x22));
                g2.fillRoundRect(0, 0, w, h, arc, arc);
                g2.setColor(new Color(0x25, 0x25, 0x33));
                g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
                g2.setColor(new Color(0x3E, 0x3E, 0x52));
                g2.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(8, 7, w - 9, h - 8);
            } else if (blocked) {
                g2.setColor(new Color(0x5B, 0x18, 0x1C));
                g2.fillRoundRect(0, 0, w, h, arc, arc);
                g2.setColor(new Color(0xEF, 0x44, 0x44));
                g2.setStroke(new BasicStroke(1.4f));
                g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
                g2.setColor(new Color(0xFC, 0xA5, 0xA5));
                drawCenteredText(g2, w, h);
            } else {
                boolean hover = getModel().isRollover();
                g2.setColor(hover ? new Color(0x34, 0x34, 0x4A) : new Color(0x28, 0x28, 0x38));
                g2.fillRoundRect(0, 0, w, h, arc, arc);
                g2.setColor(hover ? Color.decode(Theme.ACCENT) : new Color(0x3D, 0x3D, 0x52));
                g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
                g2.setColor(new Color(0xDC, 0xDC, 0xE8));
                drawCenteredText(g2, w, h);
            }
            g2.dispose();
        }

        private void drawCenteredText(Graphics2D g2, int w, int h) {
            g2.setFont(getFont());
            FontMetrics fm = g2.getFontMetrics();
            int x = (w - fm.stringWidth(colText)) / 2;
            int y = (h - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(colText, x, y);
        }
    }
}