package com.companion.ui;

import com.companion.model.*;
import com.companion.model.ChatMessage.Role;
import com.companion.service.*;
import com.companion.util.JsonUtil;

import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.intellijthemes.*;
import com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMaterialDarkerIJTheme;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import javax.swing.event.*;
import java.awt.*;
import java.awt.event.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 主窗口
 */
public class MainFrame extends JFrame {

    // --- data ---
    private AppConfig config;
    private final AiService aiService = new AiService();
    private final RemindEngine remindEngine = new RemindEngine();

    // --- 对话管理 ---
    private DefaultListModel<String> sessionListModel;
    private JList<String> sessionList;

    // --- UI components ---
    private JTable taskTable;
    private TaskTableModel taskTableModel;
    private JTextPane chatArea;
    private JTextField chatInput;
    private JButton sendBtn;
    private JComboBox<String> providerCombo;
    private JLabel statusLabel;
    private JCheckBox remindEnabledCb;
    private JLabel clockLabel;
    private JPanel chatCardsPanel;
    private JScrollPane chatScrollPane;
    private boolean streaming = false;

    // --- 桌宠 / 托盘 ---
    private MascotWindow mascot;
    private TrayIcon trayIcon;

    // --- colors ---
    private final Color userBubbleBg = new Color(59, 130, 246);
    private final Color userBubbleFg = Color.WHITE;
    private final Color aiBubbleBg = new Color(243, 244, 246);
    private final Color aiBubbleFg = new Color(30, 41, 59);
    private final Color errorBubbleBg = new Color(254, 226, 226);
    private final Color errorBubbleFg = new Color(153, 27, 27);

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    // region ------------------------------------------------------------------ Init

    public MainFrame() {
        config = ConfigService.getInstance().loadLast();

        setupLookAndFeel();
    setTitle("每日陪伴助手");
        setSize(1100, 750);
        setMinimumSize(new Dimension(900, 600));
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        // 恢复背景图和声音
        if (config.getBackgroundImagePath() != null) {
            try { bgImage = new ImageIcon(config.getBackgroundImagePath()).getImage(); } catch (Exception ignored) {}
        }
        String savedPreset = config.getSoundPreset();
        if (savedPreset != null && !savedPreset.isEmpty()) {
            try { SoundService.setCurrentPreset(SoundService.Preset.valueOf(savedPreset)); } catch (Exception ignored) {}
        }
        if (config.getCustomSoundPath() != null) {
            File f = new File(config.getCustomSoundPath());
            if (f.exists()) { SoundService.setCustomAudioFile(f); }
        }

        // 恢复语音播报设置
        VoiceService.setEnabled(config.isVoiceEnabled());
        VoiceService.setVoiceName(config.getVoiceName());
        VoiceService.setRate(config.getVoiceRate());
        VoiceService.setVolume(config.getVoiceVolume());

        initMenuBar();
        initUI();
        setupMascotAndTray();
        initRemindEngine();

        setVisible(true);
    }

    private void setupLookAndFeel() {
        UiKit.applyGlobalStyle();
    }

    // endregion

    // region --------------------------------------------------------------- Menu

    private void initMenuBar() {
        JMenuBar mb = new JMenuBar();

        // --- File ---
        JMenu fileMenu = new JMenu("文件");
        JMenuItem newItem = new JMenuItem("新建配置");
        newItem.addActionListener(e -> newConfig());
        JMenuItem openItem = new JMenuItem("打开配置...");
        openItem.addActionListener(e -> openConfig());
        JMenuItem saveItem = new JMenuItem("保存");
        saveItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_S, InputEvent.CTRL_DOWN_MASK));
        saveItem.addActionListener(e -> saveConfig());
        JMenuItem saveAsItem = new JMenuItem("另存为...");
        saveAsItem.addActionListener(e -> saveAsConfig());
        JMenuItem deleteItem = new JMenuItem("删除配置...");
        deleteItem.addActionListener(e -> deleteConfig());
        fileMenu.add(newItem);
        fileMenu.add(openItem);
        fileMenu.add(saveItem);
        fileMenu.add(saveAsItem);
        fileMenu.addSeparator();
        fileMenu.add(deleteItem);
        mb.add(fileMenu);

        // --- View ---
        JMenu viewMenu = new JMenu("视图");
        JMenuItem lightTheme = new JMenuItem("浅色主题");
        lightTheme.addActionListener(e -> switchTheme(true));
        JMenuItem darkTheme = new JMenuItem("深色主题");
        darkTheme.addActionListener(e -> switchTheme(false));
        viewMenu.add(lightTheme);
        viewMenu.add(darkTheme);
        viewMenu.addSeparator();
        JMenuItem bgImageItem = new JMenuItem("设置背景图片...");
        bgImageItem.addActionListener(e -> chooseBackgroundImage());
        JMenuItem defaultBgItem = new JMenuItem("使用内置淡雅背景");
        defaultBgItem.addActionListener(e -> {
            bgImage = null;
            bgEnabled = true;
            config.setBackgroundImagePath(null);
            repaint();
            statusLabel.setText("已切换到内置淡雅背景");
        });
        JMenuItem noBgItem = new JMenuItem("关闭背景(纯色)");
        noBgItem.addActionListener(e -> {
            bgEnabled = false;
            repaint();
            statusLabel.setText("背景已关闭");
        });
        JMenuItem bgOpacityItem = new JMenuItem("背景浓度...");
        bgOpacityItem.addActionListener(e -> {
            String val = JOptionPane.showInputDialog(this,
                    "背景浓度 (0=几乎看不见, 100=最明显)\n数值越小越淡越不影响阅读。\n当前: " + bgVisibility,
                    String.valueOf(bgVisibility));
            if (val != null) {
                try {
                    int v = Integer.parseInt(val.trim());
                    if (v >= 0 && v <= 100) { bgVisibility = v; bgEnabled = true; repaint(); }
                    else JOptionPane.showMessageDialog(this, "请输入 0-100 之间的数值");
                } catch (NumberFormatException ignored) {}
            }
        });
        viewMenu.add(bgImageItem);
        viewMenu.add(defaultBgItem);
        viewMenu.add(noBgItem);
        viewMenu.add(bgOpacityItem);
        viewMenu.addSeparator();
        JMenuItem petImageItem = new JMenuItem("设置桌宠形象图片...");
        petImageItem.addActionListener(e -> chooseMascotImage());
        JMenuItem petDefaultItem = new JMenuItem("恢复默认萌宠形象");
        petDefaultItem.addActionListener(e -> {
            config.setMascotImagePath(null);
            if (mascot != null) mascot.setImagePath(null);
            statusLabel.setText("已恢复默认桌宠形象");
        });
        JCheckBoxMenuItem petEnableItem = new JCheckBoxMenuItem("最小化时缩成桌宠", config.isMascotEnabled());
        petEnableItem.addActionListener(e -> config.setMascotEnabled(petEnableItem.isSelected()));
        JMenuItem petNowItem = new JMenuItem("立即缩成桌宠");
        petNowItem.addActionListener(e -> minimizeToMascot());
        viewMenu.add(petImageItem);
        viewMenu.add(petDefaultItem);
        viewMenu.add(petEnableItem);
        viewMenu.add(petNowItem);
        mb.add(viewMenu);

        // Sound menu
        JMenu soundMenu = new JMenu("声音");
        for (int i = 0; i < SoundService.getPresetNames().size(); i++) {
            String name = SoundService.getPresetNames().get(i);
            SoundService.Preset preset = SoundService.Preset.values()[i];
            JMenuItem item = new JMenuItem(name);
            item.addActionListener(e -> {
                SoundService.setCurrentPreset(preset);
                config.setSoundPreset(preset.name());
                statusLabel.setText("提示音: " + name);
                SoundService.playReminder();
            });
            soundMenu.add(item);
        }
        soundMenu.addSeparator();
        JMenuItem importSoundItem = new JMenuItem("导入音频文件...");
        importSoundItem.addActionListener(e -> importSoundFile());
        soundMenu.add(importSoundItem);
        soundMenu.addSeparator();
        JMenuItem voiceItem = new JMenuItem("温柔女声播报设置...");
        voiceItem.addActionListener(e -> showVoiceSettingsDialog());
        soundMenu.add(voiceItem);
        mb.add(soundMenu);

        // --- AI ---
        JMenu aiMenu = new JMenu("AI");
        JMenuItem aiConfigItem = new JMenuItem("配置 AI 提供商...");
        aiConfigItem.addActionListener(e -> showAiConfigDialog());
        JMenuItem clearChat = new JMenuItem("清空当前对话");
        clearChat.addActionListener(e -> {
            chatHistory().clear();
            renderChatCards();
        });
        aiMenu.add(aiConfigItem);
        aiMenu.add(clearChat);
        mb.add(aiMenu);

        setJMenuBar(mb);
    }

    // endregion

    // region ----------------------------------------------------------- Main UI

    private void initUI() {
        setupBackgroundPanel();

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        splitPane.setDividerLocation(520);
        splitPane.setResizeWeight(0.5);
        splitPane.setOpaque(false);

        JPanel leftPanel = buildLeftPanel();
        JPanel rightPanel = buildRightPanel();
        splitPane.setLeftComponent(leftPanel);
        splitPane.setRightComponent(rightPanel);

        backgroundPanel.add(splitPane, BorderLayout.CENTER);

        // Bottom status bar
        JPanel statusBar = new JPanel(new BorderLayout());
        statusBar.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        statusBar.setOpaque(false);
        statusLabel = new JLabel("就绪");
        statusBar.add(statusLabel, BorderLayout.WEST);

        remindEnabledCb = new JCheckBox("[通知] 提醒已开启");
        remindEnabledCb.setSelected(config.isRemindEnabled());
        remindEnabledCb.addActionListener(e -> {
            config.setRemindEnabled(remindEnabledCb.isSelected());
            remindEnabledCb.setText(remindEnabledCb.isSelected() ? "[通知] 提醒已开启" : "[通知] 提醒已关闭");
        });
        statusBar.add(remindEnabledCb, BorderLayout.EAST);

        backgroundPanel.add(statusBar, BorderLayout.SOUTH);

        // Title bar with clock —— 渐变头栏
        JPanel topBar = UiKit.gradientBar(UiKit.ACCENT, UiKit.PINK);
        topBar.setBorder(BorderFactory.createEmptyBorder(10, 20, 6, 20));

        JLabel title = new JLabel("🌸 每日陪伴助手");
        title.setForeground(Color.WHITE);
        title.setFont(new Font("Microsoft YaHei", Font.BOLD, 18));
        topBar.add(title, BorderLayout.WEST);

        JPanel rightBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        rightBox.setOpaque(false);
        clockLabel = new JLabel();
        clockLabel.setForeground(new Color(255, 255, 255, 235));
        clockLabel.setFont(new Font("Microsoft YaHei", Font.BOLD, 15));
        updateClock();
        new javax.swing.Timer(1000, e -> updateClock()).start();
        JButton petBtn = new JButton("缩成桌宠");
        petBtn.setFocusPainted(false);
        petBtn.setForeground(UiKit.ACCENT_DARK);
        petBtn.setBackground(Color.WHITE);
        petBtn.putClientProperty("JButton.buttonType", "roundRect");
        petBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        petBtn.addActionListener(e -> minimizeToMascot());
        rightBox.add(clockLabel);
        rightBox.add(petBtn);
        topBar.add(rightBox, BorderLayout.EAST);

        backgroundPanel.add(topBar, BorderLayout.NORTH);
    }

    private JPanel buildLeftPanel() {
        UiKit.CardPanel card = new UiKit.CardPanel("今日任务表");
        JPanel panel = card.getBody();

        // --- Table ---
        taskTableModel = new TaskTableModel(config.getTasks());
        taskTable = new JTable(taskTableModel);
        taskTable.setRowHeight(34);
        taskTable.setShowGrid(false);
        taskTable.setIntercellSpacing(new Dimension(0, 0));
        taskTable.setGridColor(new Color(229, 231, 235));
        taskTable.setSelectionBackground(UiKit.ACCENT_SOFT);
        taskTable.setSelectionForeground(UiKit.TEXT_MAIN);
        taskTable.setFont(new Font(UiKit.UI_FONT, Font.PLAIN, 13));
        taskTable.getTableHeader().setFont(new Font(UiKit.UI_FONT, Font.BOLD, 13));
        taskTable.getTableHeader().setForeground(UiKit.TEXT_SUB);
        taskTable.getTableHeader().setOpaque(false);
        taskTable.getTableHeader().setBackground(new Color(255, 255, 255, 120));

        // 列宽
        taskTable.getColumnModel().getColumn(0).setPreferredWidth(36);   // id
        taskTable.getColumnModel().getColumn(1).setPreferredWidth(58);   // 开始
        taskTable.getColumnModel().getColumn(2).setPreferredWidth(58);   // 结束
        taskTable.getColumnModel().getColumn(3).setPreferredWidth(110);  // 事项
        taskTable.getColumnModel().getColumn(4).setPreferredWidth(95);   // 开始文案
        taskTable.getColumnModel().getColumn(5).setPreferredWidth(95);   // 结束文案
        taskTable.getColumnModel().getColumn(6).setPreferredWidth(52);   // 标签
        taskTable.getColumnModel().getColumn(7).setPreferredWidth(44);   // 启用

        // 透明单元格渲染器：让背景透出，同时保持文字清晰；选中行不透明高亮
        TransparentCellRenderer leftR = new TransparentCellRenderer(SwingConstants.LEFT);
        TransparentCellRenderer centerR = new TransparentCellRenderer(SwingConstants.CENTER);
        for (int i = 0; i < taskTable.getColumnCount(); i++) {
            taskTable.getColumnModel().getColumn(i).setCellRenderer(leftR);
        }
        for (int i : new int[]{0, 1, 2, 6, 7}) {
            taskTable.getColumnModel().getColumn(i).setCellRenderer(centerR);
        }
        taskTable.setOpaque(false);
        taskTable.setBackground(new Color(255, 255, 255, 0));
        taskTable.setFillsViewportHeight(true);

        JScrollPane tableScroll = new JScrollPane(taskTable);
        tableScroll.setOpaque(false);
        tableScroll.getViewport().setOpaque(false);
        tableScroll.setBorder(BorderFactory.createEmptyBorder());
        panel.add(tableScroll, BorderLayout.CENTER);

        // --- Buttons ---
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        btnPanel.setOpaque(false);
        JButton addBtn = UiKit.primaryButton("+ 添加任务");
        addBtn.addActionListener(e -> showTaskEditDialog(null));
        JButton editBtn = UiKit.softButton("编辑");
        editBtn.addActionListener(e -> {
            int row = taskTable.getSelectedRow();
            if (row < 0) { JOptionPane.showMessageDialog(this, "请先选中一行"); return; }
            DailyTask t = config.getTasks().get(row);
            showTaskEditDialog(t);
        });
        JButton delBtn = UiKit.softButton("删除");
        delBtn.addActionListener(e -> {
            int row = taskTable.getSelectedRow();
            if (row < 0) { JOptionPane.showMessageDialog(this, "请先选中一行"); return; }
            DailyTask t = config.getTasks().get(row);
            config.getTasks().remove(t);
            taskTableModel.fireTableDataChanged();
        });

        btnPanel.add(addBtn);
        btnPanel.add(editBtn);
        btnPanel.add(delBtn);
        panel.add(btnPanel, BorderLayout.SOUTH);

        return card;
    }

    private JPanel buildRightPanel() {
        UiKit.CardPanel card = new UiKit.CardPanel("AI 对话助手");
        JPanel panel = card.getBody();

        // --- 模型选择器 ---
        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        topBar.setOpaque(false);
        topBar.add(new JLabel("模型:"));
        providerCombo = new JComboBox<>();
        refreshProviderCombo();
        providerCombo.addActionListener(e -> {
            int idx = providerCombo.getSelectedIndex();
            if (idx >= 0 && idx < config.getAiProviders().size()) {
                config.setActiveAiProviderIndex(idx);
            }
        });
        topBar.add(providerCombo);

        JButton configBtn = UiKit.softButton("配置");
        configBtn.addActionListener(e -> showAiConfigDialog());
        topBar.add(configBtn);

        panel.add(topBar, BorderLayout.NORTH);

        // ===== 对话历史列表 =====
        JPanel sessionPanel = new JPanel(new BorderLayout());
        sessionPanel.setOpaque(false);
        sessionPanel.setBorder(UiKit.pad(2, 0, 2, 0));
        JLabel sessTitle = new JLabel("对话历史");
        sessTitle.setForeground(UiKit.TEXT_SUB);
        sessTitle.setFont(new Font(UiKit.UI_FONT, Font.BOLD, 12));
        sessTitle.setBorder(UiKit.pad(0, 2, 4, 0));
        sessionPanel.add(sessTitle, BorderLayout.NORTH);
        sessionPanel.setPreferredSize(new Dimension(180, 120));
        sessionListModel = new DefaultListModel<>();
        sessionList = new JList<>(sessionListModel);
        sessionList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        sessionList.setOpaque(false);
        sessionList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean sel, boolean focus) {
                Component c = super.getListCellRendererComponent(list, value, index, sel, focus);
                if (c instanceof JComponent) ((JComponent) c).setOpaque(sel);
                return c;
            }
        });
        sessionList.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            String selected = sessionList.getSelectedValue();
            if (selected != null) {
                // 从 "标题  [id]" 中提取 id
                int lb = selected.lastIndexOf('[');
                int rb = selected.lastIndexOf(']');
                if (lb >= 0 && rb > lb) {
                    String sessionId = selected.substring(lb + 1, rb);
                    switchToSession(sessionId);
                }
            }
        });
        JScrollPane sessScroll = new JScrollPane(sessionList);
        sessScroll.setOpaque(false);
        sessScroll.getViewport().setOpaque(false);
        sessionPanel.add(sessScroll, BorderLayout.CENTER);

        JPanel sessBtnPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        sessBtnPanel.setOpaque(false);
        JButton newChatBtn = UiKit.softButton("+ 新对话");
        newChatBtn.addActionListener(e -> newChatSession());
        JButton delChatBtn = UiKit.softButton("删除");
        delChatBtn.addActionListener(e -> deleteCurrentSession());
        JButton renameBtn = UiKit.softButton("重命名");
        renameBtn.addActionListener(e -> renameCurrentSession());
        sessBtnPanel.add(newChatBtn);
        sessBtnPanel.add(delChatBtn);
        sessBtnPanel.add(renameBtn);
        sessionPanel.add(sessBtnPanel, BorderLayout.SOUTH);

        // 右侧面板用 split 拆分：上→对话历史，下→聊天区
        JSplitPane rightSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT);
        rightSplit.setTopComponent(sessionPanel);
        rightSplit.setResizeWeight(0.25);
        rightSplit.setOpaque(false);

        // --- Chat cards ---
        chatCardsPanel = new JPanel();
        chatCardsPanel.setLayout(new BoxLayout(chatCardsPanel, BoxLayout.Y_AXIS));
        chatCardsPanel.setOpaque(false);

        chatScrollPane = new JScrollPane(chatCardsPanel);
        chatScrollPane.setBorder(null);
        chatScrollPane.setOpaque(false);
        chatScrollPane.getViewport().setOpaque(false);
        chatScrollPane.getVerticalScrollBar().setUnitIncrement(16);

        JPanel chatInnerPanel = new JPanel(new BorderLayout());
        chatInnerPanel.setOpaque(false);
        chatInnerPanel.add(chatScrollPane, BorderLayout.CENTER);

        // --- Input ---
        JPanel inputPanel = new JPanel(new BorderLayout(5, 0));
        inputPanel.setOpaque(false);
        inputPanel.setBorder(BorderFactory.createEmptyBorder(8, 5, 5, 5));
        chatInput = new JTextField();
        chatInput.setFont(new Font("Microsoft YaHei", Font.PLAIN, 14));
        chatInput.putClientProperty("JTextField.placeholderText", "和我聊聊吧~ 回车发送");
        chatInput.addActionListener(e -> sendMessage());
        chatInput.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER && e.isShiftDown()) {
                    chatInput.setText(chatInput.getText() + "\n");
                }
            }
        });
        inputPanel.add(chatInput, BorderLayout.CENTER);

        sendBtn = UiKit.primaryButton("发送");
        sendBtn.addActionListener(e -> sendMessage());
        inputPanel.add(sendBtn, BorderLayout.EAST);

        chatInnerPanel.add(inputPanel, BorderLayout.SOUTH);
        rightSplit.setBottomComponent(chatInnerPanel);
        rightSplit.setDividerLocation(180);
        rightSplit.setResizeWeight(0.25);
        rightSplit.setOpaque(false);
        panel.add(rightSplit, BorderLayout.CENTER);

        // 在 sessionListModel 创建之后才刷新
        refreshSessionList();

        return card;
    }

    // endregion

    // region ---------------------------------------------------------- Reminders

    private void initRemindEngine() {
        remindEngine.setOnRemind((text, onConfirm) -> {
            // 若当前已缩成桌宠：在桌宠头顶弹气泡，不打断用户；点击气泡/桌宠即恢复窗口
            if (mascot != null && mascot.isVisible() && !isVisible()) {
                mascot.showBubble(text);
                if (onConfirm != null) onConfirm.run();
                return;
            }
            setVisible(true);
            toFront();
            int choice = JOptionPane.showOptionDialog(this,
                    text, "提醒",
                    JOptionPane.DEFAULT_OPTION,
                    JOptionPane.INFORMATION_MESSAGE,
                    null,
                    new String[]{"[OK] 知道了"},
                    "[OK] 知道了");
            // 无论点击"知道了"还是关闭弹窗，都视为确认
            if (onConfirm != null) onConfirm.run();
        });
        remindEngine.start(config);
    }

    // endregion

    // region ------------------------------------------------------- Mascot / Tray

    /** 初始化桌宠窗口、系统托盘，并监听最小化事件。 */
    private void setupMascotAndTray() {
        mascot = new MascotWindow();
        mascot.setMascotSize(config.getMascotSize());
        mascot.setImagePath(config.getMascotImagePath());
        mascot.setOnOpen(this::openFromMascot);
        mascot.setOnSetImage(this::chooseMascotImage);
        mascot.setOnExit(() -> {
            ConfigService.getInstance().saveLast(config);
            System.exit(0);
        });

        // 监听「最小化」→ 缩成桌宠
        addWindowStateListener(e -> {
            if ((e.getNewState() & Frame.ICONIFIED) != 0) {
                SwingUtilities.invokeLater(this::minimizeToMascot);
            }
        });

        setupTray();
    }

    /** 缩成桌宠：主窗口从任务栏隐藏，桌面显示形象。 */
    private void minimizeToMascot() {
        if (!config.isMascotEnabled()) return;
        setState(Frame.NORMAL);   // 复位状态，避免下次恢复卡在最小化
        setVisible(false);
        mascot.showMascot();
    }

    /** 从桌宠/托盘恢复主界面。 */
    private void openFromMascot() {
        mascot.hideMascot();
        setVisible(true);
        setState(Frame.NORMAL);
        setExtendedState(getExtendedState() & ~Frame.ICONIFIED);
        toFront();
        requestFocus();
    }

    private void chooseMascotImage() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("选择桌宠形象（推荐透明 PNG）");
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                "图片文件 (png, gif, jpg)", "png", "gif", "jpg", "jpeg", "bmp"));
        if (fc.showOpenDialog(mascot.isVisible() ? mascot : this) == JFileChooser.APPROVE_OPTION) {
            String path = fc.getSelectedFile().getAbsolutePath();
            config.setMascotImagePath(path);
            mascot.setImagePath(path);
            if (statusLabel != null) statusLabel.setText("桌宠形象: " + fc.getSelectedFile().getName());
        }
    }

    private void setupTray() {
        if (!SystemTray.isSupported()) return;
        try {
            Image icon = buildTrayIconImage();

            // 用 Swing 的 JPopupMenu 代替 AWT PopupMenu：
            // AWT 原生托盘菜单在 jpackage 打包的 exe 里会因 sun.jnu.encoding 不一致把中文显示成方块，
            // JPopupMenu 走 Java2D 绘制（雅黑字体），不经过原生字符串转换，从根上避免乱码。
            final JDialog invoker = new JDialog();
            invoker.setUndecorated(true);
            invoker.setSize(1, 1);
            invoker.setAlwaysOnTop(true);
            try { invoker.setBackground(new Color(0, 0, 0, 0)); } catch (Exception ignored) {}

            JPopupMenu menu = new JPopupMenu();
            JMenuItem openItem = new JMenuItem("打开主界面");
            openItem.addActionListener(e -> { invoker.setVisible(false); openFromMascot(); });
            JMenuItem petItem = new JMenuItem("缩成桌宠");
            petItem.addActionListener(e -> { invoker.setVisible(false); minimizeToMascot(); });
            JMenuItem exitItem = new JMenuItem("退出");
            exitItem.addActionListener(e -> {
                invoker.setVisible(false);
                ConfigService.getInstance().saveLast(config);
                System.exit(0);
            });
            menu.add(openItem);
            menu.add(petItem);
            menu.addSeparator();
            menu.add(exitItem);
            menu.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {
                @Override public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent e) {}
                @Override public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e) {
                    SwingUtilities.invokeLater(() -> invoker.setVisible(false));
                }
                @Override public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e) {
                    invoker.setVisible(false);
                }
            });

            trayIcon = new TrayIcon(icon, "每日陪伴助手");
            trayIcon.setImageAutoSize(true);
            trayIcon.addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { maybePopup(e); }
                @Override public void mouseReleased(MouseEvent e) { maybePopup(e); }
                @Override public void mouseClicked(MouseEvent e) {
                    if (SwingUtilities.isLeftMouseButton(e) && e.getClickCount() >= 2) openFromMascot();
                }
                private void maybePopup(MouseEvent e) {
                    if (!e.isPopupTrigger()) return;
                    invoker.setLocation(e.getXOnScreen(), e.getYOnScreen());
                    invoker.setVisible(true);
                    menu.show(invoker, 0, 0);
                }
            });
            SystemTray.getSystemTray().add(trayIcon);
        } catch (Exception ignored) {
        }
    }

    /** 画一个简单的圆形托盘图标（薰衣草底 + 笑脸）。 */
    private Image buildTrayIconImage() {
        int n = 32;
        java.awt.image.BufferedImage img =
                new java.awt.image.BufferedImage(n, n, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(UiKit.ACCENT);
        g2.fillOval(2, 2, n - 4, n - 4);
        g2.setColor(Color.WHITE);
        g2.fillOval(10, 12, 4, 5);
        g2.fillOval(18, 12, 4, 5);
        g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawArc(11, 17, 10, 7, 200, 140);
        g2.dispose();
        return img;
    }

    /** 温柔女声播报设置对话框。 */
    private void showVoiceSettingsDialog() {
        JDialog dlg = new JDialog(this, "温柔女声播报设置", true);
        dlg.setSize(460, 340);
        dlg.setLocationRelativeTo(this);
        dlg.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 12, 8, 12);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        JCheckBox enableCb = new JCheckBox("提醒时用语音朗读文案", config.isVoiceEnabled());

        JComboBox<String> voiceCombo = new JComboBox<>();
        voiceCombo.setEditable(false);
        voiceCombo.addItem(config.getVoiceName());   // 先放当前值，后台再补全
        voiceCombo.setSelectedItem(config.getVoiceName());

        JSlider rateSlider = new JSlider(-10, 10, config.getVoiceRate());
        rateSlider.setMajorTickSpacing(5);
        rateSlider.setPaintTicks(true);
        rateSlider.setPaintLabels(true);
        rateSlider.setOpaque(false);

        JSlider volSlider = new JSlider(0, 100, config.getVoiceVolume());
        volSlider.setMajorTickSpacing(25);
        volSlider.setPaintTicks(true);
        volSlider.setPaintLabels(true);
        volSlider.setOpaque(false);

        // 后台拉取系统语音列表填充下拉框
        new Thread(() -> {
            java.util.List<String> voices = VoiceService.listVoices();
            SwingUtilities.invokeLater(() -> {
                if (voices.isEmpty()) return;
                String cur = (String) voiceCombo.getSelectedItem();
                voiceCombo.removeAllItems();
                for (String v : voices) voiceCombo.addItem(v);
                if (cur != null && voices.contains(cur)) voiceCombo.setSelectedItem(cur);
            });
        }, "voice-list").start();

        int r = 0;
        gbc.gridx = 0; gbc.gridy = r; gbc.gridwidth = 2;
        dlg.add(enableCb, gbc); r++;
        gbc.gridwidth = 1;
        gbc.gridx = 0; gbc.gridy = r; dlg.add(new JLabel("语音"), gbc);
        gbc.gridx = 1; gbc.gridy = r; dlg.add(voiceCombo, gbc); r++;
        gbc.gridx = 0; gbc.gridy = r; dlg.add(new JLabel("语速(越小越温柔)"), gbc);
        gbc.gridx = 1; gbc.gridy = r; dlg.add(rateSlider, gbc); r++;
        gbc.gridx = 0; gbc.gridy = r; dlg.add(new JLabel("音量"), gbc);
        gbc.gridx = 1; gbc.gridy = r; dlg.add(volSlider, gbc); r++;

        if (!VoiceService.isAvailable()) {
            gbc.gridx = 0; gbc.gridy = r; gbc.gridwidth = 2;
            JLabel warn = new JLabel("（当前系统不支持系统语音，仅 Windows 可用）");
            warn.setForeground(UiKit.TEXT_SUB);
            dlg.add(warn, gbc); r++; gbc.gridwidth = 1;
        }

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton tryBtn = UiKit.softButton("试听");
        JButton okBtn = UiKit.primaryButton("保存");
        JButton cancelBtn = UiKit.softButton("取消");
        btns.add(tryBtn); btns.add(cancelBtn); btns.add(okBtn);
        gbc.gridx = 0; gbc.gridy = r; gbc.gridwidth = 2;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        dlg.add(btns, gbc);

        // 试听：即时套用当前滑块值朗读一句
        tryBtn.addActionListener(e -> {
            Object v = voiceCombo.getSelectedItem();
            if (v != null) VoiceService.setVoiceName(v.toString());
            VoiceService.setRate(rateSlider.getValue());
            VoiceService.setVolume(volSlider.getValue());
            VoiceService.speakNow("你好呀，我会在这里温柔地陪着你哦。");
        });

        okBtn.addActionListener(e -> {
            boolean en = enableCb.isSelected();
            Object v = voiceCombo.getSelectedItem();
            String vn = v != null ? v.toString() : config.getVoiceName();
            int rate = rateSlider.getValue();
            int vol = volSlider.getValue();
            config.setVoiceEnabled(en);
            config.setVoiceName(vn);
            config.setVoiceRate(rate);
            config.setVoiceVolume(vol);
            VoiceService.setEnabled(en);
            VoiceService.setVoiceName(vn);
            VoiceService.setRate(rate);
            VoiceService.setVolume(vol);
            statusLabel.setText("语音播报: " + (en ? "已开启" : "已关闭"));
            dlg.dispose();
        });
        cancelBtn.addActionListener(e -> dlg.dispose());

        dlg.setVisible(true);
    }

    // endregion

    // region ------------------------------------------------------------- Chat

    /** 获取当前活跃对话历史 */
    private List<ChatMessage> chatHistory() {
        return config.getActiveChatHistory();
    }

    /** 获取所有 ChatSession */
    private Map<String, ChatSession> sessions() {
        if (config.getChatSessions() == null) {
            config.setChatSessions(new LinkedHashMap<>());
        }
        return config.getChatSessions();
    }

    private JPanel createChatCard(ChatMessage msg) {
        JPanel card = new JPanel(new BorderLayout());
        boolean isUser = msg.getRole() == Role.USER;
        boolean isError = msg.getRole() == Role.ERROR;

        // 水平对齐
        JPanel wrapper = new JPanel(new FlowLayout(
                isUser ? FlowLayout.RIGHT : FlowLayout.LEFT, 0, 2));
        wrapper.setOpaque(false);

        // 气泡配色
        Color bg = isUser ? UiKit.USER_BG : (isError ? UiKit.ERR_BG : UiKit.AI_BG);
        Color fg = isUser ? UiKit.USER_FG : (isError ? UiKit.ERR_FG : UiKit.AI_FG);
        String fgHex = String.format("#%02x%02x%02x", fg.getRed(), fg.getGreen(), fg.getBlue());

        // 文本区域（HTML，保留 emoji 渲染），透明背景交给圆角气泡绘制
        JTextPane textPane = new JTextPane();
        textPane.setContentType("text/html; charset=UTF-8");
        textPane.setEditable(false);
        textPane.setOpaque(false);

        String content = msg.getContent()
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\n", "<br>");
        textPane.setText("<html><head><meta charset='UTF-8'></head>"
                + "<body style='font-family: \"Segoe UI Emoji\", \"Segoe UI\", \"Microsoft YaHei\", "
                + "\"Noto Color Emoji\", \"Apple Color Emoji\", sans-serif; "
                + "font-size:13px; margin:0; color:" + fgHex + ";'>"
                + content + "</body></html>");
        textPane.setForeground(fg);

        // 限制宽度
        textPane.setSize(360, Short.MAX_VALUE);
        Dimension pref = textPane.getPreferredSize();
        int maxW = 340;
        if (pref.width > maxW) {
            textPane.setSize(maxW, Short.MAX_VALUE);
            pref = textPane.getPreferredSize();
        }
        textPane.setPreferredSize(new Dimension(Math.min(pref.width, maxW), pref.height));

        UiKit.Bubble bubble = new UiKit.Bubble(textPane, bg, isUser);
        wrapper.add(bubble);
        card.add(wrapper, BorderLayout.CENTER);

        // 角色标签
        JLabel roleLabel = new JLabel(isUser ? "我" : (isError ? "错误" : "助手"));
        roleLabel.setFont(new Font("Microsoft YaHei", Font.PLAIN, 10));
        roleLabel.setForeground(UiKit.TEXT_SUB);
        roleLabel.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
        if (isUser) roleLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        card.add(roleLabel, isUser ? BorderLayout.EAST : BorderLayout.WEST);

        card.setOpaque(false);
        card.setMaximumSize(new Dimension(Short.MAX_VALUE, pref.height + 40));
        return card;
    }

    private void renderChatCards() {
        List<ChatMessage> history = chatHistory();
        chatCardsPanel.removeAll();

        // 如果对话为空，显示欢迎提示
        if (history == null || history.isEmpty()) {
            JPanel welcomePanel = new JPanel();
            welcomePanel.setLayout(new BoxLayout(welcomePanel, BoxLayout.Y_AXIS));
            welcomePanel.setOpaque(false);

            JLabel iconLabel = new JLabel("Daily Companion", SwingConstants.CENTER);
            iconLabel.setFont(new Font("Microsoft YaHei", Font.BOLD, 22));
            iconLabel.setForeground(new Color(148, 163, 184));
            iconLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

            JLabel hintLabel = new JLabel("<html><div style='text-align:center;color:#94a3b8;font-size:13px;'>"
                    + "在下方输入你的问题<br>AI 助手会帮你解答<br><br>"
                    + "支持 OpenAI / DeepSeek / Claude / Ollama<br>"
                    + "请在菜单 [AI -> 配置 AI 提供商] 中设置 API</div></html>",
                    SwingConstants.CENTER);
            hintLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

            welcomePanel.add(Box.createVerticalStrut(80));
            welcomePanel.add(iconLabel);
            welcomePanel.add(Box.createVerticalStrut(16));
            welcomePanel.add(hintLabel);
            welcomePanel.add(Box.createVerticalGlue());

            chatCardsPanel.add(welcomePanel);
        } else {
            for (ChatMessage msg : history) {
                chatCardsPanel.add(createChatCard(msg));
                chatCardsPanel.add(Box.createVerticalStrut(4));
            }
        }

        // 在聊天卡片外面包一个 glue 确保内容从顶部开始
        chatCardsPanel.add(Box.createVerticalGlue());

        chatCardsPanel.revalidate();
        chatCardsPanel.repaint();
        // 滚动到底部
        SwingUtilities.invokeLater(() -> {
            JScrollBar bar = chatScrollPane.getVerticalScrollBar();
            bar.setValue(bar.getMaximum());
        });
    }

    private void sendMessage() {
        if (streaming) return;
        String text = chatInput.getText().trim();
        if (text.isEmpty()) return;

        AiProviderConfig aiCfg = config.getActiveAiProvider();
        if (aiCfg == null) {
            JOptionPane.showMessageDialog(this,
                    "请先在菜单 AI → 配置 AI 提供商 中设置 API", "提示", JOptionPane.WARNING_MESSAGE);
            return;
        }

        List<ChatMessage> history = chatHistory();

        // Add user message
        ChatMessage userMsg = new ChatMessage(Role.USER, text);
        history.add(userMsg);
        renderChatCards();
        chatInput.setText("");
        sendBtn.setEnabled(false);
        streaming = true;
        statusLabel.setText("AI 思考中...");

        // 自动标题
        ChatSession activeSess = config.getOrCreateActiveSession();
        if (activeSess.getTitle().equals("新对话")) {
            activeSess.autoTitle();
            refreshSessionList();
        }

        // Placeholder
        ChatMessage assistantMsg = new ChatMessage(Role.ASSISTANT, "");
        history.add(assistantMsg);
        renderChatCards();

        // Stream callback
        CompletableFuture.runAsync(() -> {
            try {
                // 传入不含"刚加入的用户消息"和"空占位助手消息"的历史，
                // 当前输入 text 由 chat() 内部追加，避免用户消息重复发送。
                List<ChatMessage> priorHistory = history.subList(0, Math.max(0, history.size() - 2));
                ChatMessage result = aiService.chat(aiCfg, priorHistory,
                        text, delta -> {
                            assistantMsg.setContent(assistantMsg.getContent() + delta);
                            SwingUtilities.invokeLater(this::renderChatCards);
                        });
                SwingUtilities.invokeLater(() -> {
                    int idx = history.size() - 1;
                    history.set(idx, result);
                    renderChatCards();
                    streaming = false;
                    sendBtn.setEnabled(true);
                    statusLabel.setText("就绪");
                });
            } catch (IOException ex) {
                SwingUtilities.invokeLater(() -> {
                    List<ChatMessage> h = chatHistory();
                    int idx = h.size() - 1;
                    h.set(idx, new ChatMessage(Role.ERROR, "请求失败: " + ex.getMessage()));
                    renderChatCards();
                    streaming = false;
                    sendBtn.setEnabled(true);
                    statusLabel.setText("错误");
                });
            }
        });
    }

    // endregion

    // region -------------------------------------------------------------- Task Dialogs

    private void showTaskEditDialog(DailyTask existing) {
        JDialog dlg = new JDialog(this, existing == null ? "添加任务" : "编辑任务", true);
        dlg.setSize(440, 430);
        dlg.setLocationRelativeTo(this);
        dlg.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 8, 5, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // 时间选择 — 可编辑下拉框（既可选也可手填 HH:mm）
        JComboBox<String> startTimeCombo = new JComboBox<>();
        startTimeCombo.setEditable(true);
        JComboBox<String> endTimeCombo = new JComboBox<>();
        endTimeCombo.setEditable(true);
        // 填充常见时间点（每5分钟）
        for (int h = 0; h < 24; h++) {
            for (int m = 0; m < 60; m += 5) {
                String t = String.format("%02d:%02d", h, m);
                startTimeCombo.addItem(t);
                endTimeCombo.addItem(t);
            }
        }

        JTextField contentField = new JTextField(20);
        JTextField remindField = new JTextField(20);
        JTextField endRemindField = new JTextField(20);
        remindField.putClientProperty("JTextField.placeholderText", "留空则自动生成：该开始「事项」了哦~");
        endRemindField.putClientProperty("JTextField.placeholderText", "留空则自动生成：「事项」结束啦，休息一下~");
        // 标签 — 可编辑下拉框
        JComboBox<String> tagCombo = new JComboBox<>(new String[]{"工作", "学习", "休息", "运动", "娱乐", "餐饮", "通勤", "阅读", "其他"});
        tagCombo.setEditable(true);
        JCheckBox enabledCb = new JCheckBox("启用", true);

        if (existing != null) {
            if (existing.getStartTime() != null)
                startTimeCombo.setSelectedItem(existing.getStartTime().format(TIME_FMT));
            if (existing.getEndTime() != null)
                endTimeCombo.setSelectedItem(existing.getEndTime().format(TIME_FMT));
            contentField.setText(existing.getContent());
            remindField.setText(existing.getRemindText());
            endRemindField.setText(existing.getEndRemindText());
            tagCombo.setSelectedItem(existing.getTag() != null ? existing.getTag() : "");
            enabledCb.setSelected(existing.isEnabled());
        }

        int row = 0;
        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 1; gbc.weighty = 0; gbc.fill = GridBagConstraints.HORIZONTAL;
        dlg.add(new JLabel("开始时间"), gbc);
        gbc.gridx = 1; gbc.gridy = row; gbc.gridwidth = 3;
        dlg.add(startTimeCombo, gbc);
        row++;

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 1;
        dlg.add(new JLabel("结束时间"), gbc);
        gbc.gridx = 1; gbc.gridy = row; gbc.gridwidth = 3;
        dlg.add(endTimeCombo, gbc);
        row++;

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 1;
        dlg.add(new JLabel("事项"), gbc);
        gbc.gridx = 1; gbc.gridy = row; gbc.gridwidth = 3;
        dlg.add(contentField, gbc);
        row++;

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 1;
        dlg.add(new JLabel("开始文案"), gbc);
        gbc.gridx = 1; gbc.gridy = row; gbc.gridwidth = 3;
        dlg.add(remindField, gbc);
        row++;

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 1;
        dlg.add(new JLabel("结束文案"), gbc);
        gbc.gridx = 1; gbc.gridy = row; gbc.gridwidth = 3;
        dlg.add(endRemindField, gbc);
        row++;

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 1;
        dlg.add(new JLabel("标签"), gbc);
        gbc.gridx = 1; gbc.gridy = row; gbc.gridwidth = 1;
        dlg.add(tagCombo, gbc);
        gbc.gridx = 2; gbc.gridy = row; gbc.gridwidth = 2;
        dlg.add(enabledCb, gbc);
        row++;

        // Buttons
        JPanel btnPanel = new JPanel();
        JButton okBtn = new JButton("确定");
        JButton cancelBtn = new JButton("取消");
        btnPanel.add(okBtn);
        btnPanel.add(cancelBtn);
        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 4;
        dlg.add(btnPanel, gbc);

        okBtn.addActionListener(e -> {
            try {
                LocalTime st = parseTime((String) startTimeCombo.getSelectedItem());
                LocalTime et = parseTime((String) endTimeCombo.getSelectedItem());
                if (st == null || et == null) {
                    JOptionPane.showMessageDialog(dlg, "时间格式错误，请使用 HH:mm 格式（如 09:30）"); return;
                }
                if (!et.isAfter(st)) {
                    JOptionPane.showMessageDialog(dlg, "结束时间必须晚于开始时间"); return;
                }
                String content = contentField.getText().trim();
                if (content.isEmpty()) {
                    JOptionPane.showMessageDialog(dlg, "事项内容不能为空"); return;
                }

                Object tagObj = tagCombo.getSelectedItem();
                String tag = tagObj != null ? tagObj.toString().trim() : "";

                if (existing != null) {
                    existing.setStartTime(st);
                    existing.setEndTime(et);
                    existing.setContent(content);
                    existing.setRemindText(remindField.getText().trim());
                    existing.setEndRemindText(endRemindField.getText().trim());
                    existing.setTag(tag);
                    existing.setEnabled(enabledCb.isSelected());
                } else {
                    int id = config.getTasks().isEmpty() ? 1
                            : config.getTasks().stream().mapToInt(DailyTask::getId).max().orElse(0) + 1;
                    DailyTask t = new DailyTask(id, st, et, content,
                            remindField.getText().trim(), enabledCb.isSelected(), tag);
                    t.setEndRemindText(endRemindField.getText().trim());
                    config.getTasks().add(t);
                }
                taskTableModel.fireTableDataChanged();
                remindEngine.reset();
                dlg.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, "输入格式错误: " + ex.getMessage());
            }
        });
        cancelBtn.addActionListener(e -> dlg.dispose());

        dlg.setVisible(true);
    }

    // endregion

    private LocalTime parseTime(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return LocalTime.parse(s.trim(), TIME_FMT);
        } catch (Exception e) {
            return null;
        }
    }

    // region --------------------------------------------------------- AI Config

    private void showAiConfigDialog() {
        JDialog dlg = new JDialog(this, "AI 提供商配置", true);
        dlg.setSize(600, 520);
        dlg.setLocationRelativeTo(this);
        dlg.setLayout(new BorderLayout());

        // Tabular list of providers
        List<AiProviderConfig> providers = config.getAiProviders();
        DefaultListModel<String> listModel = new DefaultListModel<>();
        for (AiProviderConfig p : providers) listModel.addElement(p.getProviderName());
        JList<String> providerList = new JList<>(listModel);
        providerList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JScrollPane listScroll = new JScrollPane(providerList);
        listScroll.setPreferredSize(new Dimension(200, 300));

        // Edit form
        JPanel formPanel = new JPanel(new GridBagLayout());
        formPanel.setBorder(BorderFactory.createTitledBorder("编辑"));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 8, 4, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JComboBox<String> typeCombo = new JComboBox<>(new String[]{
                "openai", "deepseek", "claude", "ollama", "other"
        });
        JTextField nameField = new JTextField(15);
        JTextField urlField = new JTextField(25);
        JPasswordField keyField = new JPasswordField(25);
        JComboBox<String> modelCombo = new JComboBox<>();
        modelCombo.setEditable(true);   // 可编辑，也支持手填
        JButton fetchModelsBtn = new JButton("获取模型列表");
        JTextArea promptArea = new JTextArea(4, 20);
        promptArea.setLineWrap(true);
        promptArea.setWrapStyleWord(true);

        // Fill presets for quick selection
        Map<String, String[]> presets = Map.of(
                "openai",   new String[]{"OpenAI", "https://api.openai.com/v1/chat/completions", "", "gpt-4o", "你是一个友好的每日陪伴助手"},
                "deepseek", new String[]{"DeepSeek", "https://api.deepseek.com/chat/completions", "", "deepseek-chat", "你是一个友好的每日陪伴助手"},
                "claude",   new String[]{"Claude", "https://api.anthropic.com/v1/messages", "", "claude-sonnet-5-20250915", "你是一个友好的每日陪伴助手"},
                "ollama",   new String[]{"Ollama", "http://localhost:11434/api/chat", "", "llama3", "你是一个友好的每日陪伴助手"},
                "other",    new String[]{"其他", "", "", "", ""}
        );

        // 选中预设时自动填充；但 providerList 切换时不受影响

        typeCombo.addActionListener(ev -> {
            String type = (String) typeCombo.getSelectedItem();
            String[] preset = presets.getOrDefault(type, new String[]{"", "", "", "", ""});
            nameField.setText(preset[0]);
            urlField.setText(preset[1]);
            modelCombo.setSelectedItem(preset[3]);
            promptArea.setText(preset[4]);
        });

        // Select first provider if exists
        if (!providers.isEmpty()) {
            providerList.setSelectedIndex(0);
            loadProviderToForm(providers.get(0), typeCombo, nameField, urlField, keyField, modelCombo, promptArea);
        }

        providerList.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            int idx = providerList.getSelectedIndex();
            if (idx >= 0 && idx < providers.size()) {
                loadProviderToForm(providers.get(idx), typeCombo, nameField, urlField, keyField, modelCombo, promptArea);
            }
        });

        // ===== 获取模型列表按钮 =====
        fetchModelsBtn.addActionListener(e -> {
            fetchModelsBtn.setEnabled(false);
            fetchModelsBtn.setText("获取中...");
            new Thread(() -> {
                try {
                    String apiType = (String) typeCombo.getSelectedItem();
                    String nameStr = nameField.getText().trim().isEmpty() ? apiType : nameField.getText().trim();
                    String urlStr = urlField.getText().trim();
                    // URL 为空时用预设值
                    if (urlStr.isEmpty()) {
                        urlStr = switch (apiType) {
                            case "openai" -> "https://api.openai.com/v1/chat/completions";
                            case "deepseek" -> "https://api.deepseek.com/chat/completions";
                            case "claude" -> "https://api.anthropic.com/v1/messages";
                            case "ollama" -> "http://localhost:11434/api/chat";
                            default -> "";
                        };
                    }
                    if (urlStr.isEmpty()) {
                        SwingUtilities.invokeLater(() -> {
                            JOptionPane.showMessageDialog(dlg, "请先填写 API URL", "提示", JOptionPane.WARNING_MESSAGE);
                            fetchModelsBtn.setEnabled(true);
                            fetchModelsBtn.setText("获取模型列表");
                        });
                        return;
                    }
                    AiProviderConfig tmpCfg = new AiProviderConfig(
                            nameStr, apiType, urlStr,
                            new String(keyField.getPassword()), "ignored",
                            ""
                    );
                    List<String> models = aiService.fetchModels(tmpCfg);
                    SwingUtilities.invokeLater(() -> {
                        modelCombo.removeAllItems();
                        if (models.isEmpty()) {
                            modelCombo.addItem("(无模型或API不支持)");
                            JOptionPane.showMessageDialog(dlg,
                                    "未能获取模型列表。\n\n可能原因：\n• API 不支持 /models 接口\n• API Key 不正确\n• 网络不通\n\n提示：Claude 不支持模型列表 API，请手动填写。",
                                    "获取失败", JOptionPane.WARNING_MESSAGE);
                        } else {
                            for (String m : models) {
                                modelCombo.addItem(m);
                            }
                            JOptionPane.showMessageDialog(dlg,
                                    "成功获取 " + models.size() + " 个模型", "成功", JOptionPane.INFORMATION_MESSAGE);
                        }
                        fetchModelsBtn.setEnabled(true);
                        fetchModelsBtn.setText("获取模型列表");
                    });
                } catch (Exception ex) {
                    SwingUtilities.invokeLater(() -> {
                        JOptionPane.showMessageDialog(dlg, "获取失败: " + ex.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
                        fetchModelsBtn.setEnabled(true);
                        fetchModelsBtn.setText("获取模型列表");
                    });
                }
            }).start();
        });

        int row = 0;
        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 1; gbc.weighty = 0; gbc.fill = GridBagConstraints.HORIZONTAL;
        formPanel.add(new JLabel("API 类型"), gbc);
        gbc.gridx = 1; gbc.gridy = row++; formPanel.add(typeCombo, gbc);

        gbc.gridx = 0; gbc.gridy = row;
        formPanel.add(new JLabel("名称"), gbc);
        gbc.gridx = 1; gbc.gridy = row++; formPanel.add(nameField, gbc);

        gbc.gridx = 0; gbc.gridy = row;
        formPanel.add(new JLabel("API URL"), gbc);
        gbc.gridx = 1; gbc.gridy = row++; formPanel.add(urlField, gbc);

        gbc.gridx = 0; gbc.gridy = row;
        formPanel.add(new JLabel("API Key"), gbc);
        gbc.gridx = 1; gbc.gridy = row++; formPanel.add(keyField, gbc);

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 1;
        formPanel.add(new JLabel("模型"), gbc);
        // 模型下拉框 + 获取按钮
        JPanel modelRow = new JPanel(new BorderLayout(5, 0));
        modelRow.add(modelCombo, BorderLayout.CENTER);
        modelRow.add(fetchModelsBtn, BorderLayout.EAST);
        gbc.gridx = 1; gbc.gridy = row; gbc.gridwidth = 2;
        formPanel.add(modelRow, gbc);
        row++;

        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 2;
        formPanel.add(new JLabel("系统提示词:"), gbc);
        gbc.gridx = 0; gbc.gridy = ++row; gbc.gridwidth = 2;
        gbc.fill = GridBagConstraints.BOTH; gbc.weighty = 1;
        formPanel.add(new JScrollPane(promptArea), gbc);
        row++;

        JSplitPane centerSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listScroll, formPanel);
        centerSplit.setDividerLocation(200);
        dlg.add(centerSplit, BorderLayout.CENTER);

        // Buttons
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton addBtn = new JButton("+ 新增");
        JButton saveBtn = new JButton("保存当前");
        JButton delBtn = new JButton("X 删除");
        JButton closeBtn = new JButton("关闭");

        addBtn.addActionListener(e -> {
            String type = (String) typeCombo.getSelectedItem();
            buildAndSaveProvider(typeCombo, nameField, urlField, keyField, modelCombo, promptArea, listModel, providerList, -1);
        });

        saveBtn.addActionListener(e -> {
            int idx = providerList.getSelectedIndex();
            if (idx < 0) {
                // 没选列表框里的项：当新增加来处理
                buildAndSaveProvider(typeCombo, nameField, urlField, keyField, modelCombo, promptArea, listModel, providerList, -1);
                return;
            }
            buildAndSaveProvider(typeCombo, nameField, urlField, keyField, modelCombo, promptArea, listModel, providerList, idx);
        });

        delBtn.addActionListener(e -> {
            int idx = providerList.getSelectedIndex();
            if (idx < 0) return;
            if (JOptionPane.showConfirmDialog(dlg, "确定删除 「" + providers.get(idx).getProviderName() + "」？",
                    "确认", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                providers.remove(idx);
                listModel.remove(idx);
                if (listModel.size() > 0) providerList.setSelectedIndex(0);
                if (config.getActiveAiProviderIndex() >= providers.size()) {
                    config.setActiveAiProviderIndex(Math.max(0, providers.size() - 1));
                }
            }
        });

        closeBtn.addActionListener(e -> {
            refreshProviderCombo();
            dlg.dispose();
        });

        btnPanel.add(addBtn);
        btnPanel.add(saveBtn);
        btnPanel.add(delBtn);
        btnPanel.add(closeBtn);
        dlg.add(btnPanel, BorderLayout.SOUTH);

        dlg.setVisible(true);
    }

    private void loadProviderToForm(AiProviderConfig cfg, JComboBox<String> typeCombo,
                                     JTextField name, JTextField url, JPasswordField key,
                                     JComboBox<String> modelCombo, JTextArea prompt) {
        typeCombo.setSelectedItem(cfg.getApiType());
        name.setText(cfg.getProviderName());
        url.setText(cfg.getApiUrl());
        key.setText(cfg.getApiKey());
        modelCombo.removeAllItems();
        if (cfg.getModel() != null && !cfg.getModel().isBlank()) {
            modelCombo.addItem(cfg.getModel());
            modelCombo.setSelectedItem(cfg.getModel());
        } else {
            // 没有模型时给个默认提示
            modelCombo.addItem("");
        }
        prompt.setText(cfg.getSystemPrompt() != null ? cfg.getSystemPrompt() : "");
    }

    private void buildAndSaveProvider(JComboBox<String> typeCombo, JTextField name,
                                      JTextField url, JPasswordField key,
                                      JComboBox<String> modelCombo, JTextArea prompt,
                                      DefaultListModel<String> listModel, JList<String> providerList,
                                      int editIndex) {
        String apiType = (String) typeCombo.getSelectedItem();
        String nameStr = name.getText().trim();
        if (nameStr.isEmpty()) {
            // 自动用类型生成名
            nameStr = switch (apiType) {
                case "openai" -> "OpenAI";
                case "deepseek" -> "DeepSeek";
                case "claude" -> "Claude";
                case "ollama" -> "Ollama";
                default -> "自定义AI";
            };
        }
        String urlStr = url.getText().trim();
        if (urlStr.isEmpty()) {
            // 自动填默认 URL
            urlStr = switch (apiType) {
                case "openai" -> "https://api.openai.com/v1/chat/completions";
                case "deepseek" -> "https://api.deepseek.com/chat/completions";
                case "claude" -> "https://api.anthropic.com/v1/messages";
                case "ollama" -> "http://localhost:11434/api/chat";
                default -> "";
            };
        }
        if (urlStr.isEmpty()) {
            JOptionPane.showMessageDialog(null, "请填写 API URL");
            return;
        }

        Object modelObj = modelCombo.getSelectedItem();
        String modelStr = modelObj != null ? modelObj.toString().trim() : "";
        if (modelStr.isEmpty() || modelStr.startsWith("(")) {
            modelStr = switch (apiType) {
                case "openai" -> "gpt-4o";
                case "deepseek" -> "deepseek-chat";
                case "claude" -> "claude-sonnet-5-20250915";
                case "ollama" -> "llama3";
                default -> "gpt-4o";
            };
        }

        AiProviderConfig cfg = new AiProviderConfig(
                nameStr, apiType, urlStr,
                new String(key.getPassword()), modelStr,
                prompt.getText().trim()
        );

        List<AiProviderConfig> providers = config.getAiProviders();
        if (editIndex < 0) {
            // 新增
            providers.add(cfg);
            listModel.addElement(cfg.getProviderName());
            providerList.setSelectedIndex(listModel.size() - 1);
        } else {
            // 编辑
            providers.set(editIndex, cfg);
            listModel.set(editIndex, cfg.getProviderName());
        }
        JOptionPane.showMessageDialog(null, "已保存「" + cfg.getProviderName() + "」(" + cfg.getModel() + ")");
    }

    private void refreshProviderCombo() {
        providerCombo.removeAllItems();
        for (AiProviderConfig p : config.getAiProviders()) {
            providerCombo.addItem(p.getProviderName() + " (" + p.getModel() + ")");
        }
        if (providerCombo.getItemCount() == 0) {
            providerCombo.addItem("(未配置)");
        } else {
            int idx = Math.min(config.getActiveAiProviderIndex(), config.getAiProviders().size() - 1);
            providerCombo.setSelectedIndex(idx);
        }
    }

    // endregion

    // region ----------------------------------------------------- Session Management

    private void refreshSessionList() {
        sessionListModel.clear();
        Map<String, ChatSession> map = sessions();
        if (map.isEmpty()) {
            newChatSession();
            return;
        }
        for (ChatSession s : map.values()) {
            // 显示标题而非 ID
            String title = s.getTitle();
            if (title == null || title.isBlank()) title = "新对话";
            // 标题过长截断
            if (title.length() > 16) title = title.substring(0, 15) + "...";
            sessionListModel.addElement(title + "  [" + s.getId() + "]");
        }
        // 选中当前活跃会话
        String active = config.getActiveChatId();
        if (active != null && map.containsKey(active)) {
            ChatSession activeSess = map.get(active);
            String activeTitle = activeSess.getTitle();
            if (activeTitle == null || activeTitle.isBlank()) activeTitle = "新对话";
            if (activeTitle.length() > 16) activeTitle = activeTitle.substring(0, 15) + "...";
            sessionList.setSelectedValue(activeTitle + "  [" + active + "]", true);
        } else if (sessionListModel.size() > 0) {
            sessionList.setSelectedIndex(0);
            // 解析选中项提取 ID
            String selected = sessionListModel.get(0);
            String id = selected.substring(selected.lastIndexOf('[') + 1, selected.lastIndexOf(']'));
            config.setActiveChatId(id);
        }
        renderChatCards();
    }

    private void newChatSession() {
        ChatSession s = new ChatSession("新对话");
        sessions().put(s.getId(), s);
        config.setActiveChatId(s.getId());
        refreshSessionList();
    }

    private void switchToSession(String sessionId) {
        config.setActiveChatId(sessionId);
        renderChatCards();
    }

    private void deleteCurrentSession() {
        String active = config.getActiveChatId();
        if (active == null || sessions().size() <= 1) {
            // 唯一一个对话 → 清空消息但不删除
            chatHistory().clear();
            renderChatCards();
            return;
        }
        sessions().remove(active);
        // 选一个新的作为活跃
        String next = sessions().keySet().iterator().next();
        config.setActiveChatId(next);
        refreshSessionList();
        renderChatCards();
    }

    private void renameCurrentSession() {
        String active = config.getActiveChatId();
        if (active == null) return;
        ChatSession s = sessions().get(active);
        String newTitle = JOptionPane.showInputDialog(this, "对话标题:", s.getTitle());
        if (newTitle != null && !newTitle.isBlank()) {
            s.setTitle(newTitle.trim());
            refreshSessionList();
        }
    }

    private void refreshChatView() {
        renderChatCards();
        refreshSessionList();
    }

    // endregion

    // region ---------------------------------------------------- File Operations

    private void newConfig() {
        if (JOptionPane.showConfirmDialog(this,
                "新建配置将清空当前数据，是否继续？", "确认", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            config = new AppConfig();
            taskTableModel.setTasks(config.getTasks());
            taskTableModel.fireTableDataChanged();
            refreshChatView();
            renderChatCards();
            refreshProviderCombo();
            remindEngine.updateConfig(config);
        }
    }

    private void saveConfig() {
        ConfigService.getInstance().saveLast(config);
        statusLabel.setText("[OK] 已保存");
    }

    private void saveAsConfig() {
        String name = JOptionPane.showInputDialog(this, "配置文件名:");
        if (name != null && !name.isBlank()) {
            if (!name.endsWith(".json")) name += ".json";
            Path path = ConfigService.getInstance().resolveConfig(name);
            ConfigService.getInstance().saveAs(path, config);
            statusLabel.setText("[OK] 已保存至 " + name);
        }
    }

    private void openConfig() {
        List<Path> files = ConfigService.getInstance().listConfigFiles();
        if (files.isEmpty()) {
            JOptionPane.showMessageDialog(this, "没有找到配置文件");
            return;
        }
        String[] names = files.stream().map(p -> p.getFileName().toString()).toArray(String[]::new);
        String selected = (String) JOptionPane.showInputDialog(this,
                "选择要加载的配置:", "打开配置", JOptionPane.PLAIN_MESSAGE,
                null, names, names[0]);
        if (selected != null) {
            Path path = ConfigService.getInstance().resolveConfig(selected);
            config = ConfigService.getInstance().loadFrom(path);
            taskTableModel.setTasks(config.getTasks());
            taskTableModel.fireTableDataChanged();
            refreshChatView();
            renderChatCards();
            refreshProviderCombo();
            remindEngine.updateConfig(config);
            remindEnabledCb.setSelected(config.isRemindEnabled());
            statusLabel.setText("[OK] 已加载 " + selected);
        }
    }

    private void deleteConfig() {
        List<Path> files = ConfigService.getInstance().listConfigFiles();
        if (files.isEmpty()) {
            JOptionPane.showMessageDialog(this, "没有配置文件可供删除");
            return;
        }
        String[] names = files.stream().map(p -> p.getFileName().toString()).toArray(String[]::new);
        String selected = (String) JOptionPane.showInputDialog(this,
                "选择要删除的配置:", "删除配置", JOptionPane.PLAIN_MESSAGE,
                null, names, names[0]);
        if (selected != null) {
            if (JOptionPane.showConfirmDialog(this, "确定删除 「" + selected + "」？",
                    "确认", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                Path path = ConfigService.getInstance().resolveConfig(selected);
                ConfigService.getInstance().deleteConfig(path);
                statusLabel.setText("[OK] 已删除 " + selected);
            }
        }
    }

    // endregion

    // region ------------------------------------------------------------- Misc

    // ===== 背景图 =====
    private Image bgImage = null;              // 用户自定义背景图；为 null 时使用内置淡雅背景
    private boolean bgEnabled = true;          // 是否显示背景
    private int bgVisibility = 35;             // 背景浓度 0-100（越大越明显，默认较淡以保证阅读）
    private java.awt.image.BufferedImage defaultBgCache;
    private int defaultBgW = -1, defaultBgH = -1;

    private JPanel backgroundPanel;

    /** 生成内置淡雅渐变背景 —— 用户不用自己找图，一打开就有柔和背景 */
    private java.awt.image.BufferedImage getDefaultBackground(int w, int h) {
        if (w <= 0 || h <= 0) return null;
        if (defaultBgCache != null && defaultBgW == w && defaultBgH == h) return defaultBgCache;
        java.awt.image.BufferedImage img =
                new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = img.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        // 对角柔和渐变：淡紫 -> 淡青
        g2.setPaint(new GradientPaint(0, 0, new Color(0xEA, 0xE6, 0xFB),
                                      w, h, new Color(0xDD, 0xF3, 0xF7)));
        g2.fillRect(0, 0, w, h);
        // 左上角柔光晕
        g2.setPaint(new java.awt.RadialGradientPaint(
                new java.awt.geom.Point2D.Float(w * 0.28f, h * 0.22f),
                Math.max(w, h) * 0.85f,
                new float[]{0f, 1f},
                new Color[]{new Color(255, 255, 255, 170), new Color(255, 255, 255, 0)}));
        g2.fillRect(0, 0, w, h);
        g2.dispose();
        defaultBgCache = img; defaultBgW = w; defaultBgH = h;
        return img;
    }

    private void setupBackgroundPanel() {
        backgroundPanel = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);   // 先铺白底
                if (!bgEnabled) return;
                int w = getWidth(), h = getHeight();
                Image img = (bgImage != null) ? bgImage : getDefaultBackground(w, h);
                if (img == null) return;
                int iw = img.getWidth(null), ih = img.getHeight(null);
                if (iw <= 0 || ih <= 0) return;
                // cover 缩放铺满整窗
                double imgRatio = (double) iw / ih;
                double winRatio = (double) w / h;
                int dw, dh, dx, dy;
                if (imgRatio > winRatio) { dh = h; dw = (int) (h * imgRatio); dx = (w - dw) / 2; dy = 0; }
                else { dw = w; dh = (int) (w / imgRatio); dx = 0; dy = (h - dh) / 2; }
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2.drawImage(img, dx, dy, dw, dh, this);
                // 白色蒙版让背景变淡，保证上层文字清晰。bgVisibility 越大蒙版越薄。
                int veil = (int) Math.round(255 * (1.0 - bgVisibility / 100.0));
                veil = Math.max(0, Math.min(255, veil));
                g2.setColor(new Color(255, 255, 255, veil));
                g2.fillRect(0, 0, w, h);
                g2.dispose();
            }
        };
        backgroundPanel.setOpaque(true);
        backgroundPanel.setBackground(Color.WHITE);
        setContentPane(backgroundPanel);
    }

    private boolean hasBg() { return bgImage != null; }

    private void chooseBackgroundImage() {
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                "图片文件 (jpg, png, gif)", "jpg", "jpeg", "png", "gif", "bmp"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                bgImage = new ImageIcon(fc.getSelectedFile().getAbsolutePath()).getImage();
                bgEnabled = true;
                config.setBackgroundImagePath(fc.getSelectedFile().getAbsolutePath());
                repaint();
                statusLabel.setText("背景图: " + fc.getSelectedFile().getName());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "加载图片失败: " + ex.getMessage());
            }
        }
    }

    private void importSoundFile() {
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                "音频文件 (wav, aiff, au, snd)", "wav", "aiff", "au", "snd"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            if (SoundService.importAudio(fc.getSelectedFile())) {
                config.setSoundPreset("CUSTOM");
                config.setCustomSoundPath(fc.getSelectedFile().getAbsolutePath());
                SoundService.setCurrentPreset(SoundService.Preset.CUSTOM);
                statusLabel.setText("提示音: 自定义 (" + fc.getSelectedFile().getName() + ")");
                SoundService.playReminder();
            } else {
                JOptionPane.showMessageDialog(this, "导入音频失败，仅支持 WAV/AIFF/AU/SND 格式");
            }
        }
    }

    // endregion

    // region ------------------------------------------------------------- Misc

    private void switchTheme(boolean light) {
        try {
            if (light) FlatLightLaf.setup(); else FlatDarkLaf.setup();
            SwingUtilities.updateComponentTreeUI(this);
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "切换主题失败: " + e.getMessage());
        }
    }

    private void updateClock() {
        clockLabel.setText(java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd  HH:mm:ss")));
    }

    // endregion

    public AppConfig getConfig() { return config; }

    /** 透明表格单元格渲染器：未选中透明（露出背景），选中时不透明高亮 */
    static class TransparentCellRenderer extends DefaultTableCellRenderer {
        private final int align;
        TransparentCellRenderer(int align) { this.align = align; }
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean isSelected, boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            setHorizontalAlignment(align);
            setOpaque(isSelected);   // 选中行画背景高亮，其余透明
            return c;
        }
    }

    // region ------------------------------------------------------- Table Model

    static class TaskTableModel extends AbstractTableModel {
        private List<DailyTask> tasks;
        private final String[] cols = {"ID", "开始", "结束", "事项", "开始文案", "结束文案", "标签", "启用"};
        private static final DateTimeFormatter TF = DateTimeFormatter.ofPattern("HH:mm");

        TaskTableModel(List<DailyTask> tasks) { this.tasks = tasks; }

        void setTasks(List<DailyTask> tasks) { this.tasks = tasks; }

        @Override public int getRowCount() { return tasks.size(); }
        @Override public int getColumnCount() { return cols.length; }
        @Override public String getColumnName(int col) { return cols[col]; }

        @Override
        public Object getValueAt(int row, int col) {
            DailyTask t = tasks.get(row);
            return switch (col) {
                case 0 -> t.getId();
                case 1 -> t.getStartTime() != null ? t.getStartTime().format(TF) : "";
                case 2 -> t.getEndTime() != null ? t.getEndTime().format(TF) : "";
                case 3 -> t.getContent();
                case 4 -> t.getRemindText();
                case 5 -> t.getEndRemindText();
                case 6 -> t.getTag();
                case 7 -> t.isEnabled() ? "Y" : "N";
                default -> "";
            };
        }
    }

    // endregion
}
