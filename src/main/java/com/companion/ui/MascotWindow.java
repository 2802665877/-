package com.companion.ui;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;

/**
 * 桌宠窗口 —— 主窗口最小化后缩成的桌面二次元形象（豆包式）。
 *
 * 特点：
 * - 透明置顶无边框窗口，只显示形象本身
 * - 优先显示用户自定义图片（透明 PNG），否则画一个可爱的内置默认萌宠
 * - 平滑动画：上下轻浮 + 呼吸缩放 + 左右微摇 + 眨眼；出现时弹入淡入
 * - 可拖动；双击=打开主界面；右键=菜单；提醒时头顶弹出对话气泡
 */
public class MascotWindow extends JWindow {

    private static final int MARGIN = 16;       // 形象四周留白（给投影/摇摆）
    private static final int BUBBLE_AREA = 96;   // 顶部气泡预留高度

    private int mascotSize = 128;
    private BufferedImage customImage;           // 自定义形象；null 用默认萌宠

    // 回调
    private Runnable onOpen = () -> {};
    private Runnable onSetImage = () -> {};
    private Runnable onExit = () -> System.exit(0);

    // 动画状态
    private final javax.swing.Timer timer;
    private long frame = 0;
    private double appear = 0;                    // 0→1 弹入进度
    private boolean hiding = false;
    private final Random rnd = new Random();
    private long nextBlink = 60;
    private int blinkLeft = 0;                    // 剩余眨眼帧
    private double wobble = 0;                    // 单击后的抖动能量

    // 气泡
    private String bubbleText = null;
    private double bubbleAlpha = 0;
    private long bubbleHideFrame = 0;
    private boolean bubbleShowing = false;

    // 拖动
    private Point dragOffset;

    private final Canvas canvas;

    public MascotWindow() {
        setAlwaysOnTop(true);
        setFocusableWindowState(false);
        canvas = new Canvas();
        setContentPane(canvas);
        try {
            setBackground(new Color(0, 0, 0, 0)); // 逐像素透明
        } catch (Exception ignored) {
            canvas.setOpaque(true);
        }
        applySize();

        MouseAdapter ma = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) { showMenu(e); return; }
                dragOffset = e.getPoint();
            }
            @Override public void mouseDragged(MouseEvent e) {
                if (dragOffset == null) return;
                Point p = e.getLocationOnScreen();
                setLocation(p.x - dragOffset.x, p.y - dragOffset.y);
            }
            @Override public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) return;
                if (e.getClickCount() >= 2) {
                    onOpen.run();
                } else {
                    // 点到气泡 → 打开；点到形象 → 抖一下卖萌
                    if (bubbleShowing && overBubble(e.getPoint())) onOpen.run();
                    else wobble = 1.0;
                }
            }
        };
        canvas.addMouseListener(ma);
        canvas.addMouseMotionListener(ma);

        timer = new javax.swing.Timer(33, e -> tick());
    }

    // ===================== 对外接口 =====================

    public void setOnOpen(Runnable r) { if (r != null) onOpen = r; }
    public void setOnSetImage(Runnable r) { if (r != null) onSetImage = r; }
    public void setOnExit(Runnable r) { if (r != null) onExit = r; }

    public void setMascotSize(int size) {
        this.mascotSize = Math.max(64, Math.min(320, size));
        applySize();
    }

    /** 设置自定义形象图片路径；传 null 或加载失败则用默认萌宠。 */
    public void setImagePath(String path) {
        if (path == null || path.isBlank()) { customImage = null; return; }
        try { customImage = ImageIO.read(new File(path)); }
        catch (Exception e) { customImage = null; }
    }

    /** 在屏幕右下角（任务栏上方）显示桌宠，带弹入动画。 */
    public void showMascot() {
        if (!isVisible()) {
            placeBottomRight();
            appear = 0;
            hiding = false;
        }
        setVisible(true);
        toFront();
        if (!timer.isRunning()) timer.start();
    }

    /** 淡出并隐藏桌宠。 */
    public void hideMascot() {
        if (!isVisible()) return;
        hiding = true;
    }

    /** 头顶弹出一句提醒气泡（自动数秒后淡出）。 */
    public void showBubble(String text) {
        this.bubbleText = text;
        this.bubbleShowing = true;
        this.bubbleHideFrame = frame + 210; // ~7 秒
        if (!isVisible()) showMascot();
    }

    // ===================== 布局 =====================

    private void applySize() {
        int w = mascotSize + MARGIN * 2;
        int h = mascotSize + MARGIN * 2 + BUBBLE_AREA;
        Point loc = isVisible() ? getLocation() : null;
        setSize(w, h);
        if (loc != null) setLocation(loc);
        if (canvas != null) canvas.repaint();
    }

    private void placeBottomRight() {
        GraphicsConfiguration gc = getGraphicsConfiguration();
        Rectangle scr;
        Insets ins;
        if (gc != null) {
            scr = gc.getBounds();
            ins = Toolkit.getDefaultToolkit().getScreenInsets(gc);
        } else {
            Dimension d = Toolkit.getDefaultToolkit().getScreenSize();
            scr = new Rectangle(0, 0, d.width, d.height);
            ins = new Insets(0, 0, 48, 0);
        }
        int x = scr.x + scr.width - ins.right - getWidth() - 24;
        int y = scr.y + scr.height - ins.bottom - getHeight() + BUBBLE_AREA - 8;
        setLocation(x, y);
    }

    // ===================== 动画驱动 =====================

    private void tick() {
        frame++;
        if (hiding) {
            appear -= 0.12;
            if (appear <= 0) {
                appear = 0;
                hiding = false;
                setVisible(false);
                bubbleShowing = false;
                bubbleAlpha = 0;
                timer.stop();
                return;
            }
        } else if (appear < 1) {
            appear = Math.min(1, appear + 0.10);
        }

        // 眨眼调度
        if (blinkLeft > 0) {
            blinkLeft--;
        } else if (frame >= nextBlink) {
            blinkLeft = 6; // ~200ms
            nextBlink = frame + 80 + rnd.nextInt(120);
        }

        // 单击抖动衰减
        if (wobble > 0) wobble = Math.max(0, wobble - 0.06);

        // 气泡淡入淡出
        boolean fadeOut = bubbleShowing && frame >= bubbleHideFrame;
        double target = (bubbleShowing && !fadeOut) ? 1.0 : 0.0;
        bubbleAlpha += (target - bubbleAlpha) * 0.18;
        if (fadeOut && bubbleAlpha < 0.03) { bubbleShowing = false; bubbleText = null; bubbleAlpha = 0; }

        canvas.repaint();
    }

    private static double easeOutBack(double t) {
        double c1 = 1.70158, c3 = c1 + 1;
        return 1 + c3 * Math.pow(t - 1, 3) + c1 * Math.pow(t - 1, 2);
    }

    // ===================== 命中测试 / 菜单 =====================

    private Rectangle bubbleRect() {
        int w = getWidth();
        int bw = w - 8, bx = 4, by = 6, bh = BUBBLE_AREA - 18;
        return new Rectangle(bx, by, bw, bh);
    }

    private boolean overBubble(Point p) {
        return bubbleAlpha > 0.3 && bubbleRect().contains(p);
    }

    private void showMenu(MouseEvent e) {
        JPopupMenu menu = new JPopupMenu();
        JMenuItem open = new JMenuItem("打开主界面");
        open.addActionListener(a -> onOpen.run());
        JMenuItem img = new JMenuItem("设置形象图片...");
        img.addActionListener(a -> onSetImage.run());
        JMenuItem quit = new JMenuItem("退出");
        quit.addActionListener(a -> onExit.run());
        menu.add(open);
        menu.add(img);
        menu.addSeparator();
        menu.add(quit);
        menu.show(canvas, e.getX(), e.getY());
    }

    // ===================== 绘制画布 =====================

    private class Canvas extends JComponent {
        Canvas() { setOpaque(false); }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

            double t = frame / 30.0;
            double pop = easeOutBack(Math.max(0, Math.min(1, appear)));
            float alpha = (float) Math.max(0, Math.min(1, appear));
            double breathe = 1 + Math.sin(t * 1.6) * 0.025;
            double bob = Math.sin(t * 2.2) * 4;
            double sway = Math.sin(t * 1.1) * 2 + Math.sin(frame * 0.7) * wobble * 6; // 度
            double scale = pop * breathe;

            int cx = getWidth() / 2;
            int cy = getHeight() - MARGIN - mascotSize / 2 + (int) bob;

            // ---- 形象 ----
            Graphics2D gm = (Graphics2D) g2.create();
            gm.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            // 地面柔和投影
            gm.setColor(new Color(60, 50, 90, 40));
            int shW = (int) (mascotSize * 0.62), shH = (int) (mascotSize * 0.14);
            gm.fill(new Ellipse2D.Double(cx - shW / 2.0, cy + mascotSize / 2.0 - shH * 0.4, shW, shH));

            gm.translate(cx, cy);
            gm.rotate(Math.toRadians(sway));
            gm.scale(scale, scale);
            if (customImage != null) drawCustom(gm);
            else drawDefaultMascot(gm);
            gm.dispose();

            // ---- 气泡 ----
            if (bubbleAlpha > 0.02 && bubbleText != null) {
                drawBubble(g2);
            }
            g2.dispose();
        }

        private void drawCustom(Graphics2D gm) {
            int iw = customImage.getWidth(), ih = customImage.getHeight();
            double s = Math.min((double) mascotSize / iw, (double) mascotSize / ih);
            int dw = (int) (iw * s), dh = (int) (ih * s);
            gm.drawImage(customImage, -dw / 2, -dh / 2, dw, dh, null);
        }

        /** 内置默认萌宠：柔和渐变身体 + 大眼 + 腮红 + 微笑。 */
        private void drawDefaultMascot(Graphics2D gm) {
            int s = mascotSize;
            double bodyW = s * 0.82, bodyH = s * 0.88;

            // 头顶小呆毛
            gm.setColor(UiKit.ACCENT);
            gm.setStroke(new BasicStroke((float) (s * 0.03), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            GeneralPath tuft = new GeneralPath();
            tuft.moveTo(0, -bodyH / 2 + s * 0.02);
            tuft.curveTo(s * 0.02, -bodyH / 2 - s * 0.14, s * 0.14, -bodyH / 2 - s * 0.12, s * 0.10, -bodyH / 2 - s * 0.02);
            gm.draw(tuft);
            gm.setColor(UiKit.PINK);
            gm.fill(new Ellipse2D.Double(s * 0.07, -bodyH / 2 - s * 0.05, s * 0.06, s * 0.06));

            // 身体（垂直渐变）
            Shape body = new RoundRectangle2D.Double(-bodyW / 2, -bodyH / 2, bodyW, bodyH, bodyW * 0.9, bodyH * 0.9);
            gm.setPaint(new GradientPaint(0, (float) (-bodyH / 2), new Color(0xCF, 0xC8, 0xFB),
                    0, (float) (bodyH / 2), new Color(0xA9, 0x9B, 0xF2)));
            gm.fill(body);
            gm.setColor(new Color(255, 255, 255, 150));
            gm.setStroke(new BasicStroke((float) (s * 0.02)));
            gm.draw(body);

            // 高光
            gm.setColor(new Color(255, 255, 255, 90));
            gm.fill(new Ellipse2D.Double(-bodyW * 0.28, -bodyH * 0.34, bodyW * 0.32, bodyH * 0.22));

            // 腮红
            gm.setColor(new Color(0xFF, 0x9C, 0xB8, 150));
            double blush = s * 0.11;
            gm.fill(new Ellipse2D.Double(-bodyW * 0.34, s * 0.02, blush, blush * 0.7));
            gm.fill(new Ellipse2D.Double(bodyW * 0.34 - blush, s * 0.02, blush, blush * 0.7));

            // 眼睛
            double eyeDx = bodyW * 0.22, eyeY = -s * 0.04;
            double eyeW = s * 0.13, eyeH = s * 0.17;
            gm.setColor(new Color(0x3A, 0x33, 0x55));
            if (blinkLeft > 0) {
                gm.setStroke(new BasicStroke((float) (s * 0.025), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                gm.draw(new Arc2D.Double(-eyeDx - eyeW / 2, eyeY - eyeH * 0.1, eyeW, eyeH * 0.5, 200, 140, Arc2D.OPEN));
                gm.draw(new Arc2D.Double(eyeDx - eyeW / 2, eyeY - eyeH * 0.1, eyeW, eyeH * 0.5, 200, 140, Arc2D.OPEN));
            } else {
                gm.fill(new Ellipse2D.Double(-eyeDx - eyeW / 2, eyeY - eyeH / 2, eyeW, eyeH));
                gm.fill(new Ellipse2D.Double(eyeDx - eyeW / 2, eyeY - eyeH / 2, eyeW, eyeH));
                gm.setColor(Color.WHITE);
                double hl = eyeW * 0.36;
                gm.fill(new Ellipse2D.Double(-eyeDx - eyeW * 0.05, eyeY - eyeH * 0.28, hl, hl));
                gm.fill(new Ellipse2D.Double(eyeDx - eyeW * 0.05, eyeY - eyeH * 0.28, hl, hl));
            }

            // 嘴（小小微笑）
            gm.setColor(new Color(0x5A, 0x4A, 0x6E));
            gm.setStroke(new BasicStroke((float) (s * 0.02), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            gm.draw(new Arc2D.Double(-s * 0.06, s * 0.10, s * 0.12, s * 0.08, 200, 140, Arc2D.OPEN));
        }

        private void drawBubble(Graphics2D g2) {
            Graphics2D gb = (Graphics2D) g2.create();
            gb.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, bubbleAlpha)));
            Rectangle r = bubbleRect();
            int arc = 20;

            // 投影 + 白底
            gb.setColor(new Color(80, 70, 120, 40));
            gb.fill(new RoundRectangle2D.Float(r.x + 2, r.y + 3, r.width, r.height, arc, arc));
            gb.setColor(Color.WHITE);
            gb.fill(new RoundRectangle2D.Float(r.x, r.y, r.width, r.height, arc, arc));
            gb.setColor(UiKit.ACCENT_SOFT);
            gb.setStroke(new BasicStroke(1.5f));
            gb.draw(new RoundRectangle2D.Float(r.x, r.y, r.width, r.height, arc, arc));

            // 小尾巴（指向下方形象）
            int tx = getWidth() / 2;
            GeneralPath tail = new GeneralPath();
            tail.moveTo(tx - 8, r.y + r.height - 1);
            tail.lineTo(tx + 8, r.y + r.height - 1);
            tail.lineTo(tx, r.y + r.height + 12);
            tail.closePath();
            gb.setColor(Color.WHITE);
            gb.fill(tail);

            // 文本（自动换行）
            gb.setColor(UiKit.TEXT_MAIN);
            gb.setFont(new Font(UiKit.UI_FONT, Font.PLAIN, 13));
            drawWrapped(gb, bubbleText, r.x + 12, r.y + 20, r.width - 24, r.height - 16);
            gb.dispose();
        }

        private void drawWrapped(Graphics2D g2, String text, int x, int y, int maxW, int maxH) {
            FontMetrics fm = g2.getFontMetrics();
            int lineH = fm.getHeight();
            StringBuilder line = new StringBuilder();
            int curY = y, maxLines = Math.max(1, maxH / lineH), lines = 0;
            for (int i = 0; i < text.length() && lines < maxLines; i++) {
                char c = text.charAt(i);
                if (c == '\n') {
                    g2.drawString(line.toString(), x, curY);
                    line.setLength(0); curY += lineH; lines++;
                    continue;
                }
                line.append(c);
                if (fm.stringWidth(line.toString()) > maxW) {
                    String s = line.toString();
                    // 末字放到下一行
                    String draw = s.substring(0, s.length() - 1);
                    g2.drawString(draw, x, curY);
                    line = new StringBuilder(s.substring(s.length() - 1));
                    curY += lineH; lines++;
                }
            }
            if (lines < maxLines && line.length() > 0) g2.drawString(line.toString(), x, curY);
        }
    }
}
