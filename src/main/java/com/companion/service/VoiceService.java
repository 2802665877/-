package com.companion.service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * 语音播报服务 —— 温柔女声（离线）
 *
 * 通过 Windows 自带的 SAPI（System.Speech）朗读提醒文案：
 * - 默认使用中文女声 Microsoft Huihui，配合较慢语速做成温柔风格
 * - 借助 powershell 的 -EncodedCommand（UTF-16LE + Base64）传递脚本，
 *   彻底规避中文、引号、换行的转义问题
 * - 全部异步执行；开始前会打断上一句未播完的语音，避免叠音
 * - 非 Windows / 无 powershell 时静默降级（不影响提醒主流程）
 */
public class VoiceService {

    private static volatile boolean enabled = true;
    private static volatile String voiceName = "Microsoft Huihui Desktop";
    private static volatile int rate = -1;      // -10..10
    private static volatile int volume = 100;   // 0..100

    private static volatile Process currentProc;
    private static final Object procLock = new Object();

    private static final boolean IS_WINDOWS =
            System.getProperty("os.name", "").toLowerCase().contains("win");

    // ===================== 配置 =====================

    public static void setEnabled(boolean v) { enabled = v; }
    public static boolean isEnabled() { return enabled; }

    public static void setVoiceName(String name) { if (name != null && !name.isBlank()) voiceName = name; }
    public static String getVoiceName() { return voiceName; }

    public static void setRate(int r) { rate = Math.max(-10, Math.min(10, r)); }
    public static int getRate() { return rate; }

    public static void setVolume(int v) { volume = Math.max(0, Math.min(100, v)); }
    public static int getVolume() { return volume; }

    /** 系统是否具备朗读能力（Windows） */
    public static boolean isAvailable() { return IS_WINDOWS; }

    // ===================== 朗读 =====================

    /** 异步朗读一段文本（受 enabled 开关控制）。 */
    public static void speak(String text) {
        if (!enabled) return;
        speakNow(text);
    }

    /** 不看 enabled 开关，强制朗读一次（用于「试听」）。 */
    public static void speakNow(String text) {
        if (!IS_WINDOWS) return;
        final String clean = stripForSpeech(text);
        if (clean.isEmpty()) return;
        new Thread(() -> {
            try {
                stopCurrent();
                String script =
                        "$ProgressPreference='SilentlyContinue';" +
                        "Add-Type -AssemblyName System.Speech;" +
                        "$sp = New-Object System.Speech.Synthesis.SpeechSynthesizer;" +
                        "try { $sp.SelectVoice('" + psEscape(voiceName) + "') } catch {};" +
                        "$sp.Rate = " + rate + ";" +
                        "$sp.Volume = " + volume + ";" +
                        "$sp.Speak('" + psEscape(clean) + "');";
                Process p = new ProcessBuilder(
                        "powershell", "-NoProfile", "-NonInteractive", "-EncodedCommand", encode(script))
                        .redirectErrorStream(true)
                        .start();
                synchronized (procLock) { currentProc = p; }
                p.getInputStream().readAllBytes(); // 排空输出，等待播放结束
                p.waitFor();
            } catch (Exception ignored) {
            } finally {
                synchronized (procLock) { currentProc = null; }
            }
        }, "voice-speak").start();
    }

    /** 打断当前正在播放的语音。 */
    public static void stopCurrent() {
        synchronized (procLock) {
            if (currentProc != null && currentProc.isAlive()) {
                currentProc.destroy();
            }
            currentProc = null;
        }
    }

    // ===================== 语音列表（供设置界面用） =====================

    /** 查询系统已安装的语音名称；失败返回空列表。 */
    public static List<String> listVoices() {
        List<String> result = new ArrayList<>();
        if (!IS_WINDOWS) return result;
        try {
            String script =
                    "$ProgressPreference='SilentlyContinue';" +
                    "Add-Type -AssemblyName System.Speech;" +
                    "$sp = New-Object System.Speech.Synthesis.SpeechSynthesizer;" +
                    "$sp.GetInstalledVoices() | ForEach-Object { $_.VoiceInfo.Name };";
            Process p = new ProcessBuilder(
                    "powershell", "-NoProfile", "-NonInteractive", "-EncodedCommand", encode(script))
                    .start(); // 不合并错误流，避免 CLIXML 进度噪音混入语音列表
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    // 过滤空行与 PowerShell CLIXML 序列化噪音（#< CLIXML / <Objs ...>）
                    if (line.isEmpty() || line.startsWith("#<") || line.startsWith("<")) continue;
                    result.add(line);
                }
            }
            p.waitFor();
        } catch (Exception ignored) {
        }
        return result;
    }

    // ===================== 工具 =====================

    /** 将脚本按 PowerShell -EncodedCommand 约定编码：UTF-16LE 后 Base64。 */
    private static String encode(String script) {
        return Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
    }

    /** PowerShell 单引号字符串转义：' -> '' */
    private static String psEscape(String s) {
        return s == null ? "" : s.replace("'", "''");
    }

    /**
     * 清洗朗读文本：去掉 emoji / 各类符号 / 换行 / 方括号提示，
     * 只保留适合朗读的自然语言，避免女声把「⏰」念成奇怪的东西。
     */
    static String stripForSpeech(String text) {
        if (text == null) return "";
        String s = text;
        // 去掉形如「[未确认，再次提醒]」的方括号提示
        s = s.replaceAll("\\[[^\\]]*\\]", " ");
        StringBuilder sb = new StringBuilder(s.length());
        s.codePoints().forEach(cp -> {
            if (isReadable(cp)) sb.appendCodePoint(cp);
            else sb.append(' ');
        });
        // 折叠多余空白
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    /** 判断码点是否是「可朗读」的普通文字/常见标点。 */
    private static boolean isReadable(int cp) {
        if (cp == ' ' || cp == '，' || cp == '。' || cp == '！' || cp == '？'
                || cp == '、' || cp == '：' || cp == '；' || cp == '~' || cp == '～') return true;
        Character.UnicodeBlock b = Character.UnicodeBlock.of(cp);
        if (b == null) return false;
        // CJK 汉字与中文标点
        if (b == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS
                || b == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A
                || b == Character.UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION) return true;
        // 基本拉丁字母与数字
        if (cp <= 0x7F) return Character.isLetterOrDigit(cp) || ".,!?:;'\"-".indexOf(cp) >= 0;
        return false;
    }
}
