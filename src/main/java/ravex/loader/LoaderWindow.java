package ravex.loader;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.util.ArrayList;
import java.util.List;

public class LoaderWindow extends JFrame implements LoaderCallback {

    private static final Color ACCENT_BLUE = new Color(0x40, 0xA9, 0xF8);
    private static final Color TEXT_MUTED = new Color(0xFF, 0xFF, 0xFF);
    private static final Color BG_TINT = new Color(0x0A, 0x0C, 0x14, 0xC0);

    private JPanel panel;
    private Timer animTimer;
    private float animPhase = 0.0f;
    private long lastTickNanos = System.nanoTime();
    private float introSeconds = 0.0f;
    private float hoverTitleProgress = 0.0f;
    private boolean windowHovered = false;
    private Image logoImage = null;
    private Image osIcon = null;
    private String osName = getWindowsDisplayName();

    private static String getWindowsDisplayName() {
        String osNameProp = System.getProperty("os.name", "").toLowerCase();
        if (!osNameProp.contains("win")) {
            return System.getProperty("os.name", "Unknown OS");
        }
        String productName = null;
        String displayVersion = null;
        try {
            ProcessBuilder pb = new ProcessBuilder("powershell", "-NoProfile", "-Command",
                    "[Console]::OutputEncoding = [System.Text.Encoding]::UTF8; " +
                    "$os = Get-CimInstance -ClassName Win32_OperatingSystem; " +
                    "Write-Output $os.Caption; " +
                    "$v = (Get-ItemProperty 'HKLM:\\SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion'); " +
                    "Write-Output $v.DisplayVersion");
            pb.redirectErrorStream(true);
            Process p = pb.start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), java.nio.charset.StandardCharsets.UTF_8));
            String line;
            List<String> lines = new ArrayList<>();
            while ((line = r.readLine()) != null) {
                lines.add(line.trim());
            }
            p.waitFor();
            if (lines.size() >= 1 && !lines.get(0).isEmpty()) {
                productName = lines.get(0);
            }
            if (lines.size() >= 2 && !lines.get(1).isEmpty()) {
                displayVersion = lines.get(1);
            }
        } catch (Exception ignored) {}
        // Fallback to reg query if PowerShell failed
        if (productName == null) {
            try {
                Process p = new ProcessBuilder("reg", "query",
                        "HKLM\\SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion",
                        "/v", "ProductName").start();
                BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), java.nio.charset.Charset.defaultCharset()));
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.contains("ProductName")) {
                        String[] parts = line.trim().split("\\s{2,}");
                        if (parts.length >= 3) {
                            productName = parts[parts.length - 1].trim();
                        }
                    }
                }
                p.waitFor();
            } catch (Exception ignored) {}
        }
        if (displayVersion == null) {
            try {
                Process p = new ProcessBuilder("reg", "query",
                        "HKLM\\SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion",
                        "/v", "DisplayVersion").start();
                BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), java.nio.charset.Charset.defaultCharset()));
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.contains("DisplayVersion")) {
                        String[] parts = line.trim().split("\\s{2,}");
                        if (parts.length >= 3) {
                            displayVersion = parts[parts.length - 1].trim();
                        }
                    }
                }
                p.waitFor();
            } catch (Exception ignored) {}
        }
        // Fallback to ReleaseId for older Windows 10
        if (displayVersion == null) {
            try {
                Process p = new ProcessBuilder("reg", "query",
                        "HKLM\\SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion",
                        "/v", "ReleaseId").start();
                BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), java.nio.charset.Charset.defaultCharset()));
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.contains("ReleaseId")) {
                        String[] parts = line.trim().split("\\s{2,}");
                        if (parts.length >= 3) {
                            displayVersion = parts[parts.length - 1].trim();
                        }
                    }
                }
                p.waitFor();
            } catch (Exception ignored) {}
        }
        if (productName != null && displayVersion != null && !displayVersion.isEmpty()) {
            return productName + " " + displayVersion;
        } else if (productName != null) {
            return productName;
        }
        return System.getProperty("os.name", "Windows") + " " + System.getProperty("os.version", "");
    }
    private String systemInfo = "";
    private String extraInfo = "";
    private String statusText = "Initializing...";
    private int systemScore = 0;
    private int progress = 0;
    private boolean closeHovered = false;

    public LoaderWindow() {
        setSize(480, 180);
        setLocationRelativeTo(null);
        setUndecorated(true);
        setTitle("RaveX Loader :D");
        getRootPane().setOpaque(false);
        getLayeredPane().setOpaque(false);

        try {
            java.io.InputStream is = LoaderWindow.class.getResourceAsStream("/assets/ravex/textures/ravexv2.png");
            if (is != null) {
                logoImage = javax.imageio.ImageIO.read(is);
                setIconImage(logoImage);
            }
        } catch (Exception ignored) {}

        try {
            String iconRes = null;
            String os = System.getProperty("os.name", "").toLowerCase();
            if (os.contains("win")) {
                iconRes = os.contains("11") ? "/ravex/loader/icons/windows11.png"
                    : "/ravex/loader/icons/windows10.png";
            } else if (os.contains("linux")) {
                iconRes = "/ravex/loader/icons/linux.png";
            }
            if (iconRes != null) {
                java.io.InputStream is2 = LoaderWindow.class.getResourceAsStream(iconRes);
                if (is2 != null) {
                    osIcon = javax.imageio.ImageIO.read(is2);
                }
            }
        } catch (Exception ignored) {}

        panel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                drawFrame((Graphics2D) g);
            }
        };
        panel.setOpaque(false);
        panel.setBackground(new Color(0, 0, 0, 0));
        panel.setDoubleBuffered(true);
        panel.setPreferredSize(new Dimension(480, 180));

        setContentPane(panel);

        final Point[] dragStart = new Point[1];

        panel.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                windowHovered = true;
            }

            @Override
            public void mouseExited(MouseEvent e) {
                windowHovered = false;
            }

            @Override
            public void mousePressed(MouseEvent e) {
                if (e.getX() >= getWidth() - 28 && e.getY() <= 28) {
                    if (ProcessLauncher.launchedProcess != null) {
                        try { ProcessLauncher.launchedProcess.destroyForcibly(); } catch (Exception ignored) {}
                        ProcessLauncher.launchedProcess = null;
                    }
                    System.exit(0);
                } else {
                    dragStart[0] = new Point(e.getXOnScreen() - getX(), e.getYOnScreen() - getY());
                }
            }
            @Override
            public void mouseReleased(MouseEvent e) {
                dragStart[0] = null;
                setCursor(Cursor.getDefaultCursor());
            }
        });

        panel.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseDragged(MouseEvent e) {
                if (dragStart[0] != null) {
                    setLocation(e.getXOnScreen() - dragStart[0].x, e.getYOnScreen() - dragStart[0].y);
                    setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                    repaint();
                }
            }
            @Override
            public void mouseMoved(MouseEvent e) {
                boolean hovered = (e.getX() >= getWidth() - 28 && e.getY() <= 28);
                if (hovered != closeHovered) {
                    closeHovered = hovered;
                    repaint();
                }
                if (hovered) {
                    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                } else {
                    setCursor(Cursor.getDefaultCursor());
                }
            }
        });

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                applyBlurDelayed();
            }
            @Override
            public void componentResized(ComponentEvent e) {
            }
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (ProcessLauncher.launchedProcess != null) {
                    try { ProcessLauncher.launchedProcess.destroyForcibly(); } catch (Exception ignored) {}
                    ProcessLauncher.launchedProcess = null;
                }
                System.exit(0);
            }
        });

        animTimer = new Timer(16, e -> {
            long now = System.nanoTime();
            float dt = Math.min(0.05f, (now - lastTickNanos) / 1_000_000_000f);
            lastTickNanos = now;
            introSeconds += dt;

            animPhase += 0.008f;
            if (animPhase >= 1.0f) animPhase -= 1.0f;

            float target = windowHovered ? 1.0f : 0.0f;
            hoverTitleProgress += (target - hoverTitleProgress) * Math.min(1.0f, dt * 12.0f);
            if (Math.abs(target - hoverTitleProgress) < 0.002f) hoverTitleProgress = target;

            repaint();
        });
        animTimer.start();
    }

    private void applyBlurDelayed() {
        javax.swing.Timer t = new javax.swing.Timer(300, ev -> {
            try {
                AcrylicBlur.applyGlass(LoaderWindow.this);
                System.err.println("[LoaderWindow] AcrylicBlur.applyGlass invoked");
            } catch (Throwable th) {
                System.err.println("[LoaderWindow] AcrylicBlur failed: " + th);
            }
            ((javax.swing.Timer) ev.getSource()).stop();
        });
        t.setRepeats(false);
        t.start();
    }

    public void updateStatus(String text, int progress) {
        this.statusText = text;
        this.progress = progress;
        SwingUtilities.invokeLater(this::repaint);
    }

    public void setSystemScore(int score) {
        this.systemScore = score;
        SwingUtilities.invokeLater(this::repaint);
    }

    public void setError(String msg) {
        this.extraInfo = msg;
        SwingUtilities.invokeLater(this::repaint);
    }

    public void setSystemInfo(String info) {
        this.systemInfo = info;
        SwingUtilities.invokeLater(this::repaint);
    }

    public void setExtraInfo(String info) {
        this.extraInfo = info;
        SwingUtilities.invokeLater(this::repaint);
    }

    @Override
    public void update(Graphics g) {
        paint(g);
    }

    @Override
    public void paint(Graphics g) {
        paintComponents(g);
    }

    @Override
    public void dispose() {
        if (animTimer != null) animTimer.stop();
        super.dispose();
    }

    private static float clamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    private static float easeOutCubic(float value) {
        float t = clamp01(value);
        float inverted = 1.0f - t;
        return 1.0f - inverted * inverted * inverted;
    }

    private float reveal(float delay, float duration) {
        return easeOutCubic((introSeconds - delay) / duration);
    }

    private static Color withAlpha(Color color, float progress) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), (int) (255 * clamp01(progress)));
    }

    private static Color mix(Color from, Color to, float amount) {
        float t = clamp01(amount);
        return new Color(
                (int) (from.getRed() + (to.getRed() - from.getRed()) * t),
                (int) (from.getGreen() + (to.getGreen() - from.getGreen()) * t),
                (int) (from.getBlue() + (to.getBlue() - from.getBlue()) * t));
    }

    private String ellipsize(Graphics2D g, String text, int maxWidth) {
        if (text == null) return "";
        FontMetrics metrics = g.getFontMetrics();
        if (metrics.stringWidth(text) <= maxWidth) return text;
        String result = text;
        while (result.length() > 3 && metrics.stringWidth(result + "...") > maxWidth) {
            result = result.substring(0, result.length() - 1);
        }
        return result + "...";
    }

    private void drawFrame(Graphics2D g) {
        int w = getWidth(), h = getHeight();

        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_GASP);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        float frameReveal = reveal(0.0f, 0.32f);
        Graphics2D frameLayer = (Graphics2D) g.create();
        frameLayer.setComposite(AlphaComposite.SrcOver.derive(frameReveal));
        frameLayer.setColor(BG_TINT);
        frameLayer.fillRect(0, 0, w, h);
        frameLayer.setColor(ACCENT_BLUE);
        frameLayer.setStroke(new BasicStroke(1.5f));
        frameLayer.drawRoundRect(0, 0, w - 1, h - 1, 10, 10);
        frameLayer.dispose();

        float logoReveal = reveal(0.0f, 0.6f);
        if (logoReveal > 0.001f) {
            Graphics2D logoLayer = (Graphics2D) g.create();
            logoLayer.setComposite(AlphaComposite.SrcOver.derive(logoReveal));
            float logoScale = 0.84f + 0.16f * logoReveal;
            logoLayer.translate(75.0, 75.0 + (1.0f - logoReveal) * 10.0f);
            logoLayer.scale(logoScale, logoScale);
            logoLayer.translate(-75.0, -75.0);
            if (logoImage != null) {
                logoLayer.drawImage(logoImage, 25, 25, 100, 100, null);
            } else {
                logoLayer.setFont(new Font("SansSerif", Font.BOLD, 26));
                logoLayer.setColor(Color.WHITE);
                logoLayer.drawString("Rave", 25, 75);
                logoLayer.setColor(ACCENT_BLUE);
                Object oldAA2 = logoLayer.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
                logoLayer.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
                logoLayer.drawString("X", 25 + logoLayer.getFontMetrics().stringWidth("Rave"), 75);
                logoLayer.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, oldAA2);
            }
            logoLayer.dispose();
        }

        float titleReveal = reveal(0.08f, 0.55f);
        if (titleReveal > 0.001f) {
            Graphics2D titleLayer = (Graphics2D) g.create();
            titleLayer.setComposite(AlphaComposite.SrcOver.derive(titleReveal));
            titleLayer.translate(-14.0f * (1.0f - titleReveal), 6.0f * (1.0f - titleReveal));
            titleLayer.setFont(new Font("SansSerif", Font.BOLD, 30));
            int w1 = titleLayer.getFontMetrics().stringWidth("Rave");
            titleLayer.setColor(Color.WHITE);
            titleLayer.drawString("Rave", 150, 58);
            titleLayer.setColor(ACCENT_BLUE);
            Object oldAA = titleLayer.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
            titleLayer.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            titleLayer.drawString("X", 150 + w1, 58);
            titleLayer.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, oldAA);
            titleLayer.dispose();
        }

        float osReveal = reveal(0.16f, 0.55f);
        if (osReveal > 0.001f) {
            Graphics2D osLayer = (Graphics2D) g.create();
            osLayer.setComposite(AlphaComposite.SrcOver.derive(osReveal));
            osLayer.translate(-12.0f * (1.0f - osReveal), 0.0f);
            osLayer.setFont(new Font("SansSerif", Font.BOLD, 10));
            String sub = "LOADER  \u2022  " + osName;
            osLayer.setColor(Color.WHITE);
            if (osIcon != null) {
                osLayer.drawImage(osIcon, 120, 55, 32, 32, null);
            }
            int maxSubWidth = w - 160 - 32;
            sub = ellipsize(osLayer, sub, maxSubWidth);
            osLayer.drawString(sub, 160, 78);
            osLayer.dispose();
        }

        float infoReveal = reveal(0.26f, 0.5f);
        if (!systemInfo.isEmpty() && infoReveal > 0.001f) {
            Graphics2D infoLayer = (Graphics2D) g.create();
            infoLayer.setComposite(AlphaComposite.SrcOver.derive(infoReveal));
            infoLayer.translate(0.0f, 4.0f * (1.0f - infoReveal));
            infoLayer.setFont(new Font("SansSerif", Font.PLAIN, 10));
            infoLayer.setColor(TEXT_MUTED);
            infoLayer.drawString(ellipsize(infoLayer, systemInfo, w - 160), 150, 98);
            infoLayer.dispose();
        }

        float extraReveal = reveal(0.34f, 0.5f);
        if (!extraInfo.isEmpty() && extraReveal > 0.001f) {
            Graphics2D extraLayer = (Graphics2D) g.create();
            extraLayer.setComposite(AlphaComposite.SrcOver.derive(extraReveal));
            extraLayer.translate(0.0f, 4.0f * (1.0f - extraReveal));
            extraLayer.setFont(new Font("SansSerif", Font.PLAIN, 9));
            extraLayer.setColor(TEXT_MUTED);
            extraLayer.drawString(ellipsize(extraLayer, extraInfo, w - 160), 150, 115);
            extraLayer.dispose();
        }

        float statusReveal = reveal(0.42f, 0.5f);
        if (statusText != null && !statusText.isEmpty() && statusReveal > 0.001f) {
            Graphics2D statusLayer = (Graphics2D) g.create();
            statusLayer.setComposite(AlphaComposite.SrcOver.derive(statusReveal));
            statusLayer.translate(0.0f, 4.0f * (1.0f - statusReveal));
            statusLayer.setFont(new Font("SansSerif", Font.BOLD, 10));
            statusLayer.setColor(Color.WHITE);
            statusLayer.drawString(ellipsize(statusLayer, statusText, w - 160), 150, 125);
            statusLayer.dispose();
        }

        float closeReveal = reveal(0.04f, 0.4f);
        if (closeReveal > 0.001f) {
            Graphics2D closeLayer = (Graphics2D) g.create();
            closeLayer.setComposite(AlphaComposite.SrcOver.derive(closeReveal));
            if (closeHovered) {
                closeLayer.setColor(new Color(0xFF, 0x40, 0x40, 0x80));
                closeLayer.fillRoundRect(w - 28, 0, 28, 28, 6, 6);
            }
            closeLayer.setFont(new Font("SansSerif", Font.BOLD, 14));
            closeLayer.setColor(closeHovered ? Color.WHITE : TEXT_MUTED);
            closeLayer.drawString("\u2715", w - 20, 18);
            closeLayer.dispose();
        }

        float barReveal = reveal(0.36f, 0.5f);
        if (barReveal > 0.001f) {
            Graphics2D barLayer = (Graphics2D) g.create();
            barLayer.setComposite(AlphaComposite.SrcOver.derive(barReveal));
            barLayer.translate(0.0f, 3.0f * (1.0f - barReveal));

            int barX = 150, barY = 135, barW = w - 170, barH = 4;
            barLayer.setColor(new Color(0x30, 0x30, 0x38));
            barLayer.fillRoundRect(barX, barY, barW, barH, 2, 2);
            barLayer.setColor(ACCENT_BLUE);
            int progress = (int) (systemScore / 100.0f * barW);
            barLayer.fillRoundRect(barX, barY, Math.max(2, progress), barH, 2, 2);

            int cx = 75, cy = 140;
            int radius = 14;
            int dotSize = 4;
            float[] delays = {0.0f, 0.05f, 0.10f, 0.15f, 0.20f};
            barLayer.setStroke(new BasicStroke(1f));
            for (int i = 0; i < 5; i++) {
                float localT = (animPhase + delays[i]) % 1.0f;
                if (localT < 0) localT += 1.0f;

                float rot = 225f;
                float opacity = 1f;
                if (localT < 0.07f) {
                    float u = localT / 0.07f;
                    rot = 225f + (345f - 225f) * u;
                    opacity = 1f;
                } else if (localT < 0.30f) {
                    float u = (localT - 0.07f) / (0.30f - 0.07f);
                    rot = 345f + (455f - 345f) * u;
                    opacity = 1f;
                } else if (localT < 0.39f) {
                    float u = (localT - 0.30f) / (0.39f - 0.30f);
                    rot = 455f + (690f - 455f) * u;
                    opacity = 1f;
                } else if (localT < 0.70f) {
                    float u = (localT - 0.39f) / (0.70f - 0.39f);
                    rot = 690f + (815f - 690f) * u;
                    opacity = 1f;
                } else if (localT < 0.75f) {
                    float u = (localT - 0.70f) / (0.75f - 0.70f);
                    rot = 815f + (945f - 815f) * u;
                    opacity = 1f - u;
                } else {
                    rot = 945f;
                    opacity = 0f;
                }

                if (opacity <= 0f) continue;

                double rad = Math.toRadians(rot);
                int dx = cx + (int) (Math.cos(rad) * radius);
                int dy = cy + (int) (Math.sin(rad) * radius);
                int alpha = (int) (opacity * 255);
                barLayer.setColor(new Color(255, 255, 255, alpha));
                barLayer.fillOval(dx - dotSize / 2, dy - dotSize / 2, dotSize, dotSize);
            }
            barLayer.dispose();
        }

        if (hoverTitleProgress > 0.001f) {
            String hoverTitle = "RaveX Loader :D";
            g.setFont(new Font("SansSerif", Font.BOLD, 11));
            FontMetrics hoverMetrics = g.getFontMetrics();
            int totalWidth = hoverMetrics.stringWidth(hoverTitle);
            int startX = (w - totalWidth) / 2;
            for (int i = 0; i < hoverTitle.length(); i++) {
                float charReveal = clamp01(hoverTitleProgress * 1.4f - i * 0.035f);
                if (charReveal <= 0.001f) continue;
                int charX = startX + hoverMetrics.stringWidth(hoverTitle.substring(0, i));
                float wave = (float) Math.sin(animPhase * Math.PI * 4.0 + i * 0.62) * 1.5f * hoverTitleProgress;
                int charY = 18 + Math.round((1.0f - charReveal) * 7.0f + wave);
                float shimmer = (float) Math.sin(animPhase * Math.PI * 4.0 + i * 0.45) * 0.5f + 0.5f;
                Color charColor = mix(Color.WHITE, ACCENT_BLUE, 0.1f + shimmer * 0.7f);
                g.setColor(new Color(charColor.getRed(), charColor.getGreen(), charColor.getBlue(),
                        (int) (255 * charReveal)));
                g.drawString(String.valueOf(hoverTitle.charAt(i)), charX, charY);
            }
            int lineWidth = Math.round(totalWidth * easeOutCubic(hoverTitleProgress));
            if (lineWidth > 0) {
                g.setColor(new Color(ACCENT_BLUE.getRed(), ACCENT_BLUE.getGreen(), ACCENT_BLUE.getBlue(),
                        (int) (150 * hoverTitleProgress)));
                g.fillRoundRect((w - lineWidth) / 2, 22, lineWidth, 1, 1, 1);
            }
        }
    }
}
