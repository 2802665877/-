package com.companion.service;

import javax.sound.sampled.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * 声音提示服务
 * - 所有音效预先生成 byte[] 缓存，播放时直接使用零延迟
 * - 内置多种柔和提示音风格
 * - 支持导入外部 WAV 文件
 */
public class SoundService {

    private static final float SAMPLE_RATE = 44100f;
    private static volatile boolean playing = false;

    // ===================== 音效预设 =====================

    public enum Preset {
        SOFT_CHIME, WARM_PIANO, CLASSIC_DING, TRIPLE_TONE, CUSTOM
    }

    private static volatile Preset currentPreset = Preset.SOFT_CHIME;
    private static volatile File customAudioFile = null;

    // 预缓存 PCM 数据（启动时合成，零延迟播放）
    private static byte[] cachedSoftChime, cachedWarmPiano, cachedClassicDing, cachedTripleTone;
    private static volatile byte[] cachedCustom;
    private static volatile File cachedCustomFile;
    private static final Object cacheLock = new Object();

    static {
        buildCache();
    }

    private static void buildCache() {
        cachedSoftChime  = build3Tone(0.08, 0.0, 0.3, 880, 0.5, 60,
                                       0.10, 0.0, 0.3, 1100, 0.45, 50,
                                       0.20, 0.0, 0.4, 1320, 0.4, 0);
        cachedWarmPiano  = build2Tone(0.30, 0.1, 0.3, 330, 0.55, 80,
                                       0.40, 0.1, 0.4, 495, 0.5, 0);
        cachedClassicDing = build2Tone(0.15, 0.05, 0.3, 523, 0.5, 100,
                                        0.25, 0.08, 0.35, 659, 0.5, 0);
        cachedTripleTone = build3Tone(0.10, 0.02, 0.25, 523, 0.4, 80,
                                       0.10, 0.02, 0.25, 659, 0.4, 80,
                                       0.15, 0.04, 0.3,  784, 0.45, 0);
    }

    public static Preset getCurrentPreset() { return currentPreset; }
    public static void setCurrentPreset(Preset p) { currentPreset = p; }
    public static File getCustomAudioFile() { return customAudioFile; }
    public static void setCustomAudioFile(File f) {
        customAudioFile = f;
        cachedCustomFile = null;  // 强制重建
    }

    // ===================== 播放（零延迟） =====================

    public static void playReminder() {
        final byte[] data = getCachedAudio();
        if (data == null) return;
        new Thread(() -> {
            // 允许打断：正在播放时发新请求，重置 playing
            if (playing) {
                // 不跳过，直接播放新的（覆盖旧的通知音）
            }
            playing = true;
            try {
                playBytes(data);
            } catch (Exception ignored) {
            } finally {
                playing = false;
            }
        }).start();
    }

    private static byte[] getCachedAudio() {
        switch (currentPreset) {
            case SOFT_CHIME:   return cachedSoftChime;
            case WARM_PIANO:   return cachedWarmPiano;
            case CLASSIC_DING: return cachedClassicDing;
            case TRIPLE_TONE:  return cachedTripleTone;
            case CUSTOM:       return getCachedCustom();
            default:           return cachedSoftChime;
        }
    }

    private static byte[] getCachedCustom() {
        if (customAudioFile == null) return cachedSoftChime;
        if (customAudioFile == cachedCustomFile && cachedCustom != null) return cachedCustom;
        synchronized (cacheLock) {
            if (customAudioFile == cachedCustomFile && cachedCustom != null) return cachedCustom;
            try {
                byte[] buf = Files.readAllBytes(customAudioFile.toPath());
                cachedCustom = buf;
                cachedCustomFile = customAudioFile;
                return buf;
            } catch (Exception e) {
                return cachedSoftChime;
            }
        }
    }

    private static void playBytes(byte[] buf) {
        try {
            AudioFormat af;
            Clip clip;
            // 检测是 WAV 还是 PCM raw
            if (buf.length > 4 && buf[0] == 'R' && buf[1] == 'I' && buf[2] == 'F' && buf[3] == 'F') {
                // WAV 文件
                AudioInputStream ais = AudioSystem.getAudioInputStream(new ByteArrayInputStream(buf));
                clip = AudioSystem.getClip();
                clip.open(ais);
                long durationMs = clip.getMicrosecondLength() / 1000;
                clip.start();
                Thread.sleep(durationMs + 50);
                clip.close();
            } else {
                // 16-bit mono PCM
                af = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
                clip = AudioSystem.getClip();
                clip.open(af, buf, 0, buf.length);
                clip.start();
                Thread.sleep(buf.length * 1000 / 44100 / 2 + 30);
                clip.close();
            }
        } catch (Exception e) {
            java.awt.Toolkit.getDefaultToolkit().beep();
        }
    }

    // ===================== 音频合成 =====================

    private static byte[] buildEnvelopeBytes(double durationSec, double attackSec, double decaySec,
                                              int freq, double peakVolume) {
        int totalSamples = (int) (durationSec * SAMPLE_RATE);
        int attackSamples = Math.max(1, (int) (attackSec * SAMPLE_RATE));
        int decayStart = (int) (decaySec * totalSamples);
        byte[] buf = new byte[totalSamples * 2];
        for (int i = 0; i < totalSamples; i++) {
            double angle = i / (SAMPLE_RATE / freq) * 2.0 * Math.PI;
            double env;
            if (i < attackSamples) {
                // 升余弦(raised-cosine)起音：0→1 平滑过渡，消除「咔」的硬起音
                double x = (double) i / attackSamples;
                env = 0.5 - 0.5 * Math.cos(Math.PI * x);
            } else if (i < decayStart) {
                env = 1.0;
            } else {
                // 指数衰减：像真实钟/木琴的自然余韵，比线性衰减柔和很多
                double t = (double) (i - decayStart) / Math.max(1, totalSamples - decayStart);
                env = Math.exp(-4.5 * t);
            }
            if (env < 0) env = 0;
            // 结尾 6ms 强制淡到 0，保证指数余韵不会在末尾留下爆音
            int fadeSamples = (int) (0.006 * SAMPLE_RATE);
            if (i > totalSamples - fadeSamples) {
                env *= (double) (totalSamples - i) / fadeSamples;
            }
            // 减少高次谐波占比，让音色更圆润不刺耳（基音为主 + 少量二次谐波）
            double sample = (Math.sin(angle) + Math.sin(2 * angle) * 0.08 + Math.sin(3 * angle) * 0.02)
                    * 32767 * peakVolume * env;
            short val = (short) Math.max(-32767, Math.min(32767, sample));
            buf[i*2] = (byte)(val & 0xFF);
            buf[i*2+1] = (byte)((val>>8) & 0xFF);
        }
        return buf;
    }

    private static byte[] buildSilence(int ms) {
        int samples = (int)(ms * SAMPLE_RATE / 1000);
        return new byte[samples * 2];
    }

    private static byte[] concat(byte[] a, byte[] b, byte[] c) {
        byte[] r = new byte[a.length + b.length + c.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        System.arraycopy(c, 0, r, a.length + b.length, c.length);
        return r;
    }

    private static byte[] build2Tone(double d1, double a1, double dec1, int f1, double v1, int gap,
                                      double d2, double a2, double dec2, int f2, double v2, int gap2) {
        byte[] t1 = buildEnvelopeBytes(d1, a1, dec1, f1, v1);
        byte[] s1 = buildSilence(gap);
        byte[] t2 = buildEnvelopeBytes(d2, a2, dec2, f2, v2);
        if (gap2 > 0) {
            byte[] s2 = buildSilence(gap2);
            return concat(concat(t1, s1, t2), s2, new byte[0]);
        }
        return concat(t1, s1, t2);
    }

    private static byte[] build3Tone(double d1, double a1, double dec1, int f1, double v1, int gap1,
                                      double d2, double a2, double dec2, int f2, double v2, int gap2,
                                      double d3, double a3, double dec3, int f3, double v3, int gap3) {
        byte[] t1 = buildEnvelopeBytes(d1, a1, dec1, f1, v1);
        byte[] s1 = buildSilence(gap1);
        byte[] t2 = buildEnvelopeBytes(d2, a2, dec2, f2, v2);
        byte[] s2 = buildSilence(gap2);
        byte[] t3 = buildEnvelopeBytes(d3, a3, dec3, f3, v3);
        byte[] s3 = gap3 > 0 ? buildSilence(gap3) : new byte[0];
        byte[] r = new byte[t1.length + s1.length + t2.length + s2.length + t3.length + s3.length];
        int p = 0;
        System.arraycopy(t1, 0, r, p, t1.length); p += t1.length;
        System.arraycopy(s1, 0, r, p, s1.length); p += s1.length;
        System.arraycopy(t2, 0, r, p, t2.length); p += t2.length;
        System.arraycopy(s2, 0, r, p, s2.length); p += s2.length;
        System.arraycopy(t3, 0, r, p, t3.length); p += t3.length;
        System.arraycopy(s3, 0, r, p, s3.length);
        return r;
    }

    // ===================== 导入 =====================

    public static List<String> supportedExtensions() {
        return List.of("wav", "aiff", "au", "snd");
    }

    public static boolean importAudio(File file) {
        try {
            AudioInputStream ais = AudioSystem.getAudioInputStream(file);
            ais.close();
            customAudioFile = file;
            cachedCustom = null;
            cachedCustomFile = null;
            currentPreset = Preset.CUSTOM;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static List<String> getPresetNames() {
        return List.of("柔和木琴", "温暖钢琴", "经典叮咚", "三连音", "自定义音频");
    }
}
