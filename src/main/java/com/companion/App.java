package com.companion;

import com.companion.ui.MainFrame;

import javax.swing.*;

/**
 * 每日陪伴助手 — 入口
 */
public class App {
    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");

        // 关闭时保存配置
        SwingUtilities.invokeLater(() -> {
            MainFrame frame = new MainFrame();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                com.companion.service.ConfigService.getInstance().saveLast(frame.getConfig());
            }));
        });
    }
}
