package utils;

import javax.imageio.ImageIO;
import javax.swing.ImageIcon;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Shared poster path resolution, storage, cropping, and thumbnail loading.
 */
public final class Posters {

    public static final int THUMB_W = 64; // exact 2:3 aspect ratio
    public static final int THUMB_H = 96;

    public static final Path DIR = Path.of("src", "assets", "posters");
    private static final String STORED_PREFIX = "src/assets/posters/";
    private static final Path[] SEARCH_DIRS = {
            DIR,
            Path.of("bin", "assets", "posters"),
            Path.of("assets", "posters")
    };

    private Posters() {}

    /** Returns an existing posters directory if found, otherwise {@link #DIR}. */
    public static File dir() {
        for (Path p : SEARCH_DIRS) {
            File f = p.toFile();
            if (f.isDirectory()) return f;
        }
        return DIR.toFile();
    }

    /** Returns the stored relative path string for a file name inside the posters folder. */
    public static String path(String fileName) {
        return STORED_PREFIX + fileName;
    }

    /** Resolves a stored poster path (absolute, relative, or filename) to a readable file. */
    public static File resolve(String posterPath) {
        if (posterPath == null || posterPath.isBlank()) return null;
        File direct = new File(posterPath);
        if (direct.isFile()) return direct;
        String name = direct.getName();
        for (Path base : SEARCH_DIRS) {
            File candidate = base.resolve(name).toFile();
            if (candidate.isFile()) return candidate;
        }
        return null;
    }

    /** Copies a chosen poster file into {@link #DIR} (if outside) and returns the stored relative path. */
    public static String store(File selected) {
        if (selected == null) return "";
        Path postersDir = DIR.toAbsolutePath().normalize();
        Path source = selected.toPath().toAbsolutePath().normalize();

        if (source.startsWith(postersDir)) {
            return STORED_PREFIX + postersDir.relativize(source).toString().replace('\\', '/');
        }

        try {
            Files.createDirectories(postersDir);
            String fileName = selected.getName();
            Path target = postersDir.resolve(fileName);
            if (Files.exists(target)) {
                String stem = fileName;
                String ext = "";
                int dot = fileName.lastIndexOf('.');
                if (dot > 0) {
                    stem = fileName.substring(0, dot);
                    ext = fileName.substring(dot);
                }
                target = postersDir.resolve(stem + "_" + System.currentTimeMillis() + ext);
            }
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
            return STORED_PREFIX + target.getFileName();
        } catch (IOException e) {
            return selected.getAbsolutePath();
        }
    }

    /** Loads and center-crops/scales a poster file into a rounded {@link ImageIcon}. */
    public static ImageIcon loadPosterIcon(String posterPath, int targetW, int targetH) {
        File file = resolve(posterPath);
        if (file == null) return null;

        try {
            BufferedImage src = ImageIO.read(file);
            if (src == null) return null;

            BufferedImage covered = cover(src, targetW, targetH);
            BufferedImage rounded = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = rounded.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setClip(new RoundRectangle2D.Float(0, 0, targetW, targetH, Theme.ARC, Theme.ARC));
            g2.drawImage(covered, 0, 0, null);
            g2.dispose();
            return new ImageIcon(rounded);
        } catch (IOException e) {
            return null;
        }
    }

    /** Picks up to {@code count} random readable poster images from {@link #dir()}. */
    public static List<BufferedImage> pickRandom(int count) {
        File folder = dir();
        if (!folder.isDirectory()) return List.of();

        File[] listed = folder.listFiles(File::isFile);
        if (listed == null) return List.of();

        List<File> pool = new ArrayList<>(List.of(listed));
        Collections.shuffle(pool);

        List<BufferedImage> out = new ArrayList<>();
        for (File f : pool) {
            if (out.size() == count) break;
            try {
                BufferedImage img = ImageIO.read(f);
                if (img != null) out.add(img);
            } catch (IOException ignored) {
                // skip unreadable file
            }
        }
        return out;
    }

    /** Center-crops to the target ratio, then downscales in halving steps for a clean result. */
    public static BufferedImage cover(BufferedImage src, int w, int h) {
        double target = (double) w / h;
        int sw = src.getWidth(), sh = src.getHeight();
        int cw = sw, ch = sh;
        if ((double) sw / sh > target) {
            cw = (int) Math.round(sh * target);
        } else {
            ch = (int) Math.round(sw / target);
        }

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
