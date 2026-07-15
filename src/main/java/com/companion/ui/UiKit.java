package com.companion.ui;

import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.*;
import javax.swing.border.Border;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;

/**
 * UI 样式工具箱 —— 统一的柔和圆角卡片风。
 *
 * 集中放调色板、全局 LookAndFeel 设置，以及若干可复用的自绘控件
 * （圆角卡片 CardPanel、聊天气泡、渐变头栏、主色按钮），
 * 让 MainFrame 从「Swing 默认生硬样式」升级为更有观赏性的界面。
 */
public final class UiKit {

    private UiKit() {}

    // ===================== 调色板（柔和薰衣草 / 暖粉） =====================

    public static final Color ACCENT       = new Color(0x8B, 0x7C, 0xF6); // 薰衣草紫（主色）
    public static final Color ACCENT_DARK   = new Color(0x6D, 0x5C, 0xE0);
    public static final Color ACCENT_SOFT   = new Color(0xEC, 0xE9, 0xFD);
    public static final Color PINK          = new Color(0xFF, 0x8F, 0xB1); // 点缀粉
    public static final Color TEXT_MAIN     = new Color(0x2D, 0x2A, 0x45);
    public static final Color TEXT_SUB      = new Color(0x8A, 0x86, 0xA8);
    public static final Color CARD_FILL     = new Color(255, 255, 255, 205);
    public static final Color CARD_BORDER   = new Color(255, 255, 255, 220);

    // 聊天气泡
    public static final Color USER_BG   = ACCENT;
    public static final Color USER_FG   = Color.WHITE;
    public static final Color AI_BG     = new Color(0xF5, 0xF4, 0xFB);
    public static final Color AI_FG     = new Color(0x30, 0x29, 0x3B);
    public static final Color ERR_BG    = new Color(0xFD, 0xE7, 0xE7);
    public static final Color ERR_FG    = new Color(0x99, 0x1B, 0x1B);

    public static final String UI_FONT = "Microsoft YaHei";

    // ===================== 全局样式 =====================

    /** 应用柔和圆角主题（浅色）。在创建任何界面前调用。 */
    public static void applyGlobalStyle() {
        try {
            // 主色调
            FlatLightLaf.setup();
            UIManager.put("@accentColor", "#8B7CF6");

            // 圆角
            UIManager.put("Button.arc", 16);
            UIManager.put("Component.arc", 14);
            UIManager.put("TextComponent.arc", 12);
            UIManager.put("ProgressBar.arc", 12);
            UIManager.put("CheckBox.arc", 8);
            UIManager.put("ScrollBar.thumbArc", 999);
            UIManager.put("ScrollBar.thumbInsets", new Insets(2, 2, 2, 2));
            UIManager.put("ScrollBar.width", 12);
            UIManager.put("ScrollBar.track", new Color(0, 0, 0, 0));

            // 间距 / 焦点
            UIManager.put("Component.focusWidth", 1);
            UIManager.put("Button.innerFocusWidth", 0);
            UIManager.put("TextComponent.padding", new Insets(6, 10, 6, 10));

            // 弹窗更柔和
            UIManager.put("PopupMenu.borderInsets", new Insets(6, 6, 6, 6));
            UIManager.put("MenuItem.selectionArc", 10);
        } catch (Exception ignored) {
        }
        UIManager.put("defaultFont", new Font(UI_FONT, Font.PLAIN, 14));
    }

    // ===================== 圆角卡片 =====================

    /**
     * 半透明圆角卡片，替代 TitledBorder。
     * 内容请加到 {@link #getBody()}（BorderLayout、透明）。
     */
    public static class CardPanel extends JPanel {
        private final int arc = 22;
        private final JPanel body = new JPanel(new BorderLayout());

        public CardPanel(String title) {
            super(new BorderLayout());
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(6, 8, 8, 8));
            body.setOpaque(false);

            if (title != null && !title.isBlank()) {
                JPanel head = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
                head.setOpaque(false);
                head.setBorder(BorderFactory.createEmptyBorder(10, 14, 6, 12));
                JLabel dot = new JLabel("●");
                dot.setForeground(ACCENT);
                dot.setFont(new Font(UI_FONT, Font.PLAIN, 11));
                JLabel t = new JLabel(title);
                t.setForeground(TEXT_MAIN);
                t.setFont(new Font(UI_FONT, Font.BOLD, 15));
                head.add(dot);
                head.add(t);
                add(head, BorderLayout.NORTH);
            }

            JPanel bodyWrap = new JPanel(new BorderLayout());
            bodyWrap.setOpaque(false);
            bodyWrap.setBorder(BorderFactory.createEmptyBorder(0, 12, 10, 12));
            bodyWrap.add(body, BorderLayout.CENTER);
            add(bodyWrap, BorderLayout.CENTER);
        }

        public JPanel getBody() { return body; }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int x = 4, y = 3, w = getWidth() - 10, h = getHeight() - 10;
            // 柔和投影
            for (int i = 5; i >= 1; i--) {
                g2.setColor(new Color(80, 70, 120, 6));
                g2.fill(new RoundRectangle2D.Float(x - i, y - i + 3, w + i * 2, h + i * 2, arc + i, arc + i));
            }
            // 卡片主体
            g2.setColor(CARD_FILL);
            g2.fill(new RoundRectangle2D.Float(x, y, w, h, arc, arc));
            g2.setColor(CARD_BORDER);
            g2.setStroke(new BasicStroke(1.2f));
            g2.draw(new RoundRectangle2D.Float(x, y, w, h, arc, arc));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    // ===================== 渐变头栏 =====================

    /** 横向渐变面板（用作顶部 Header）。 */
    public static JPanel gradientBar(Color from, Color to) {
        JPanel p = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setPaint(new GradientPaint(0, 0, from, getWidth(), 0, to));
                g2.fillRoundRect(6, 4, getWidth() - 12, getHeight() - 8, 20, 20);
                g2.dispose();
            }
        };
        p.setOpaque(false);
        return p;
    }

    // ===================== 聊天气泡 =====================

    /**
     * 自绘圆角聊天气泡。inner 为透明的文本组件（如 JTextPane）。
     */
    public static class Bubble extends JPanel {
        private final Color bg;
        private final boolean isUser;
        private final int arc = 18;

        public Bubble(Component inner, Color bg, boolean isUser) {
            super(new BorderLayout());
            this.bg = bg;
            this.isUser = isUser;
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
            add(inner, BorderLayout.CENTER);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            // AI 气泡加一点柔和投影
            if (!isUser) {
                g2.setColor(new Color(80, 70, 120, 14));
                g2.fill(new RoundRectangle2D.Float(2, 3, w - 3, h - 3, arc, arc));
            }
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Float(0, 0, w - 2, h - 3, arc, arc));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    // ===================== 按钮 =====================

    /** 主色实心按钮（发送 / 添加等主操作）。 */
    public static JButton primaryButton(String text) {
        JButton b = new JButton(text);
        b.setForeground(Color.WHITE);
        b.setBackground(ACCENT);
        b.setFocusPainted(false);
        b.putClientProperty("JButton.buttonType", "roundRect");
        b.setFont(new Font(UI_FONT, Font.BOLD, 14));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    /** 次级柔和按钮。 */
    public static JButton softButton(String text) {
        JButton b = new JButton(text);
        b.setForeground(ACCENT_DARK);
        b.setBackground(ACCENT_SOFT);
        b.setFocusPainted(false);
        b.putClientProperty("JButton.buttonType", "roundRect");
        b.setFont(new Font(UI_FONT, Font.PLAIN, 13));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    /** 通用透明圆角边（给输入框等留白）。 */
    public static Border pad(int t, int l, int b, int r) {
        return BorderFactory.createEmptyBorder(t, l, b, r);
    }
}
