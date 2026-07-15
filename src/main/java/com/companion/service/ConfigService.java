package com.companion.service;

import com.companion.model.AppConfig;
import com.companion.util.JsonUtil;

import javax.swing.*;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 配置持久化 — JSON 文件读写
 */
public class ConfigService {

    /** 配置文件放在 jar 同目录下的 daily-companion-config 文件夹 */
    private static Path CONFIG_DIR;
    private static Path LAST_CONFIG_PATH;

    static {
        try {
            File jarDir = new File(
                ConfigService.class.getProtectionDomain().getCodeSource().getLocation().toURI()
            ).getParentFile();
            // jpackage 打包后 jar 在 "陪伴助手/app/" 下，退到 exe 同级目录
            if (jarDir != null && "app".equalsIgnoreCase(jarDir.getName())
                    && jarDir.getParentFile() != null) {
                jarDir = jarDir.getParentFile();
            }
            CONFIG_DIR = Paths.get(jarDir.getAbsolutePath(), "daily-companion-config");
        } catch (Exception e) {
            CONFIG_DIR = Paths.get(System.getProperty("user.home"), ".daily-companion");
        }
        LAST_CONFIG_PATH = CONFIG_DIR.resolve("last-config.json");
    }

    // region Singleton
    private static ConfigService instance;
    public static ConfigService getInstance() {
        if (instance == null) instance = new ConfigService();
        return instance;
    }
    private ConfigService() { ensureDir(); }
    // endregion

    private void ensureDir() {
        try { Files.createDirectories(CONFIG_DIR); } catch (IOException ignored) {}
    }

    /** 配置文件所在目录（供 UI 统一使用，避免路径不一致） */
    public Path getConfigDir() {
        return CONFIG_DIR;
    }

    /** 在配置目录下解析一个文件名 */
    public Path resolveConfig(String fileName) {
        return CONFIG_DIR.resolve(fileName);
    }

    /** 保存到默认路径 */
    public void saveLast(AppConfig config) {
        saveToFile(LAST_CONFIG_PATH, config);
    }

    /** 加载最近配置 */
    public AppConfig loadLast() {
        return loadFromFile(LAST_CONFIG_PATH);
    }

    /** 另存为 */
    public void saveAs(Path file, AppConfig config) {
        saveToFile(file, config);
    }

    /** 从指定文件加载 */
    public AppConfig loadFrom(Path file) {
        return loadFromFile(file);
    }

    /** 列出所有 .json 配置文件 */
    public List<Path> listConfigFiles() {
        try (var stream = Files.list(CONFIG_DIR)) {
            return stream
                    .filter(p -> p.toString().endsWith(".json"))
                    .sorted((a, b) -> Long.compare(b.toFile().lastModified(), a.toFile().lastModified()))
                    .collect(Collectors.toList());
        } catch (Exception e) {
            return List.of();
        }
    }

    // --- internal ---

    private void saveToFile(Path file, AppConfig config) {
        try {
            String json = JsonUtil.gson().toJson(config);
            Files.writeString(file, json);
            System.out.println("[Config] Saved to " + file);
        } catch (Exception e) {
            JOptionPane.showMessageDialog(null,
                    "保存配置失败: " + e.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
        }
    }

    private AppConfig loadFromFile(Path file) {
        if (!Files.exists(file)) return new AppConfig();
        try {
            String json = Files.readString(file);
            AppConfig config = JsonUtil.gson().fromJson(json, AppConfig.class);
            return config != null ? config : new AppConfig();
        } catch (Exception e) {
            JOptionPane.showMessageDialog(null,
                    "加载配置失败: " + e.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
            return new AppConfig();
        }
    }

    /** 删除配置文件 */
    public boolean deleteConfig(Path file) {
        try {
            Files.deleteIfExists(file);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
