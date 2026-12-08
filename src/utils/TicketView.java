package utils;

import model.Booking;

import javax.swing.JComponent;
import java.awt.*;
import java.awt.font.TextAttribute;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Draws one booking as a cinema ticket, entirely in Java2D.
 *
 * For the condensed title font, put {@code BigShouldersDisplay-Bold.ttf} in
 * {@code src/assets/fonts}. A built-in font is used when the file is missing.
 */
public class TicketView extends JComponent {

    private static final int TICKET_W = 440;
    private static final int TICKET_H = 260;
    private static final int TEAR_X = 312;
    private static final int CORNER = 32;
    private static final int NOTCH = 11;

    private static final int LEFT_X = 22;
    private static final int RIGHT_X = 154;
    private static final int LEFT_W = 122;
    private static final int RIGHT_W = 146;
    private static final int FULL_W = 276;

    private static final Color PAPER = new Color(0xF4, 0xF0, 0xE8);
    private static final Color INK = new Color(0x15, 0x13, 0x1C);
    private static final Color GRAY = new Color(0x7A, 0x76, 0x83);
    private static final Color TEAR = new Color(0xB9, 0xB4, 0xC0);
    private static final Color STAMP = new Color(0xDC, 0x26, 0x26, 200);

    private static final Path[] FONT_DIRS = {
            Path.of("src", "assets", "fonts"),
            Path.of("bin", "assets", "fonts"),
            Path.of("assets", "fonts")
    };

    private static final Font TITLE_FONT = loadTitleFont();
    private static final Font VALUE_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 15);
    private static final Font CODE_FONT = new Font(Font.MONOSPACED, Font.BOLD, 15);
    private static final Font LABEL_FONT = new Font(Font.MONOSPACED, Font.PLAIN, 10)
            .deriveFont(Map.of(TextAttribute.TRACKING, 0.15f));

    private final Booking booking;

    public TicketView(Booking booking) {
        this.booking = booking;
        var size = new Dimension(TICKET_W, TICKET_H);
        setPreferredSize(size);
        setMinimumSize(size);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g2.translate(Math.max(0, (getWidth() - TICKET_W) / 2), 0);

        drawPaper(g2);
        drawDetails(g2);
        drawStub(g2);
        if (Database.BOOKING_CANCELLED_STATUS.equalsIgnoreCase(booking.status())) {
            drawCancelledStamp(g2);
        }
        g2.dispose();
    }

    private void drawPaper(Graphics2D g2) {
        var paper = new Area(new RoundRectangle2D.Float(0, 0, TICKET_W, TICKET_H, CORNER, CORNER));
        paper.subtract(new Area(new Ellipse2D.Float(TEAR_X - NOTCH, -NOTCH, NOTCH * 2, NOTCH * 2)));
        paper.subtract(new Area(new Ellipse2D.Float(TEAR_X - NOTCH, TICKET_H - NOTCH, NOTCH * 2, NOTCH * 2)));
        g2.setColor(PAPER);
        g2.fill(paper);

        Graphics2D line = (Graphics2D) g2.create();
        line.setColor(TEAR);
        line.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10f, new float[] { 5f, 4f }, 0f));
        line.drawLine(TEAR_X, NOTCH + 2, TEAR_X, TICKET_H - NOTCH - 2);
        line.dispose();
    }

    private void drawDetails(Graphics2D g2) {
        g2.setColor(INK);
        drawFitted(g2, orDash(booking.movieTitle()).toUpperCase(Locale.ROOT), TITLE_FONT,
                30, 30, LEFT_X, 18, FULL_W, 2);

        drawLabel(g2, "DATE", LEFT_X, 102);
        drawLabel(g2, "TIME", RIGHT_X, 102);
        g2.setColor(INK);
        drawFitted(g2, formatDate(booking.showDate()), VALUE_FONT, 15, 11, LEFT_X, 105, LEFT_W, 1);
        drawFitted(g2, formatTime(booking.showTime()), VALUE_FONT, 15, 11, RIGHT_X, 105, RIGHT_W, 1);

        drawLabel(g2, "HALL", LEFT_X, 144);
        drawLabel(g2, "SEAT", RIGHT_X, 144);
        g2.setColor(INK);
        drawFitted(g2, orDash(booking.hall()), VALUE_FONT, 15, 12, LEFT_X, 147, LEFT_W, 2);
        drawFitted(g2, orDash(booking.seats()), TITLE_FONT, 30, 12, RIGHT_X, 145, RIGHT_W, 2);

        String types = booking.ticketTypes() == null ? "" : booking.ticketTypes().trim();
        String format = booking.format() == null ? "" : booking.format().trim();
        String footer = types.isEmpty() || format.isEmpty()
                ? types + format
                : types + " \u00B7 " + format;
        g2.setColor(GRAY);
        drawFitted(g2, footer.toUpperCase(Locale.ROOT), LABEL_FONT, 10, 8, LEFT_X, 219, FULL_W, 2);
    }

    private void drawStub(Graphics2D g2) {
        int centerX = TEAR_X + (TICKET_W - TEAR_X) / 2;

        g2.setColor(GRAY);
        g2.setFont(LABEL_FONT);
        drawCentered(g2, "BOOKING CODE", centerX, TICKET_H / 2 - 10);

        g2.setColor(INK);
        g2.setFont(CODE_FONT);
        drawCentered(g2, orDash(booking.code()), centerX, TICKET_H / 2 + 12);
    }

    private void drawCancelledStamp(Graphics2D g2) {
        Graphics2D stamp = (Graphics2D) g2.create();
        stamp.rotate(Math.toRadians(-15), TEAR_X / 2.0, TICKET_H / 2.0);
        stamp.setColor(STAMP);
        stamp.setStroke(new BasicStroke(4f));
        stamp.drawRoundRect(TEAR_X / 2 - 110, TICKET_H / 2 - 32, 220, 64, 14, 14);
        stamp.setFont(TITLE_FONT.deriveFont(40f));
        drawCentered(stamp, "CANCELLED", TEAR_X / 2, TICKET_H / 2 + 14);
        stamp.dispose();
    }

    private static void drawLabel(Graphics2D g2, String text, int x, int baseline) {
        g2.setColor(GRAY);
        g2.setFont(LABEL_FONT);
        g2.drawString(text, x, baseline);
    }

    private static void drawCentered(Graphics2D g2, String text, int centerX, int baseline) {
        int width = g2.getFontMetrics().stringWidth(text);
        g2.drawString(text, centerX - width / 2, baseline);
    }

    /** Wraps text into at most {@code maxLines}, shrinking down to {@code minSize} before cutting it off. */
    private static void drawFitted(Graphics2D g2, String text, Font font, int maxSize, int minSize,
                                   int x, int top, int maxWidth, int maxLines) {
        int size = maxSize;
        FontMetrics metrics;
        List<String> lines;
        while (true) {
            g2.setFont(font.deriveFont((float) size));
            metrics = g2.getFontMetrics();
            lines = wrap(text, metrics, maxWidth);

            boolean fits = lines.size() <= maxLines;
            for (String line : lines) {
                fits &= metrics.stringWidth(line) <= maxWidth;
            }
            if (fits || size <= minSize) break;
            size--;
        }

        int shown = Math.min(lines.size(), maxLines);
        for (int i = 0; i < shown; i++) {
            String line = lines.get(i);
            if (i == maxLines - 1 && lines.size() > maxLines) {
                line += "\u2026";
            }
            g2.drawString(ellipsize(line, metrics, maxWidth), x, top + size + i * (size + 2));
        }
    }

    private static List<String> wrap(String text, FontMetrics metrics, int maxWidth) {
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : text.trim().split("\\s+")) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (line.isEmpty() || metrics.stringWidth(candidate) <= maxWidth) {
                line = candidate;
            } else {
                lines.add(line);
                line = word;
            }
        }
        if (!line.isEmpty()) lines.add(line);
        return lines;
    }

    private static String ellipsize(String text, FontMetrics metrics, int maxWidth) {
        if (metrics.stringWidth(text) <= maxWidth) return text;
        String cut = text;
        while (!cut.isEmpty() && metrics.stringWidth(cut + "\u2026") > maxWidth) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + "\u2026";
    }

    private static String formatDate(String raw) {
        if (raw == null || raw.isBlank()) return "\u2014";
        try {
            LocalDate date = LocalDate.parse(raw);
            String text = date.format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH));
            return date.equals(LocalDate.now()) ? "Today, " + text : text;
        } catch (DateTimeParseException e) {
            return raw;
        }
    }

    private static String formatTime(String raw) {
        if (raw == null || raw.isBlank()) return "\u2014";
        try {
            return LocalTime.parse(raw).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH));
        } catch (DateTimeParseException e) {
            return raw;
        }
    }

    private static String orDash(String value) {
        return value == null || value.isBlank() ? "\u2014" : value.trim();
    }

    private static Font loadTitleFont() {
        for (Path dir : FONT_DIRS) {
            File[] files = dir.toFile().listFiles((folder, name) -> {
                String lower = name.toLowerCase(Locale.ROOT);
                return lower.startsWith("bigshoulders") && lower.endsWith("-bold.ttf");
            });
            if (files == null || files.length == 0) continue;
            try {
                return Font.createFont(Font.TRUETYPE_FONT, files[0]);
            } catch (FontFormatException | IOException e) {
                // fall through to the built-in font
            }
        }
        return new Font(Font.SANS_SERIF, Font.BOLD, 12)
                .deriveFont(AffineTransform.getScaleInstance(0.8, 1.0));
    }

    /** Kept local so the ticket drawing does not depend on the data access layer. */
    private static final class Database {
        private static final String BOOKING_CANCELLED_STATUS = "CANCELLED";
    }
}