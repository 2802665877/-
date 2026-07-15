package com.companion.service;

import com.companion.model.AppConfig;
import com.companion.model.DailyTask;

import javax.swing.*;
import java.time.LocalTime;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

/**
 * 定时提醒引擎 — 轮询当前时间，仅在任务开始/结束时刻触发一次提醒
 *
 * 行为规则：
 * 1. 仅在任务开始时间(±30秒窗口)触发一次提醒
 * 2. 任务结束时间同理
 * 3. 用户点击"确定"关闭弹窗 → 不再重复
 * 4. 若未确认且开启了重复提醒 → 按间隔重新通知
 * 5. 每个任务每天只提醒一次（防止无限提醒）
 */
public class RemindEngine {

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> repeatFuture;
    private AppConfig config;
    private final Set<Integer> remindedStartToday = new HashSet<>();
    private final Set<Integer> remindedEndToday = new HashSet<>();
    private String pendingRemindText = null;
    private boolean pendingConfirmed = false;

    private boolean running = false;
    private BiConsumer<String, Runnable> onRemind; // (text, onConfirmCallback)

    public void setOnRemind(BiConsumer<String, Runnable> onRemind) { this.onRemind = onRemind; }

    public void start(AppConfig config) {
        if (running) return;
        this.config = config;
        running = true;
        // 每5秒轮询，确保准点到达时1秒内触发
        scheduler.scheduleAtFixedRate(this::checkReminders, 1, 5, TimeUnit.SECONDS);
        System.out.println("[Remind] Engine started (precision: 5s, repeat: " + config.isRepeatRemind() + ")");
    }

    public void stop() {
        running = false;
        cancelRepeat();
        scheduler.shutdownNow();
        System.out.println("[Remind] Engine stopped");
    }

    public void reset() {
        remindedStartToday.clear();
        remindedEndToday.clear();
        cancelRepeat();
        pendingRemindText = null;
        pendingConfirmed = false;
    }

    /**
     * 切换到新的配置对象（新建/打开配置后调用），
     * 避免引擎仍指向旧 config 导致提醒失效。
     */
    public void updateConfig(AppConfig config) {
        this.config = config;
        reset();
    }

    /**
     * 用户确认了当前提醒
     */
    public void confirmCurrent() {
        pendingConfirmed = true;
        cancelRepeat();
        System.out.println("[Remind] User confirmed");
    }

    /**
     * 用户未确认 → 检查是否需要重复通知
     */
    private synchronized void cancelRepeat() {
        if (repeatFuture != null) {
            repeatFuture.cancel(false);
            repeatFuture = null;
        }
    }

    private void checkReminders() {
        if (config == null || !config.isRemindEnabled()) return;
        try {
            // 抹掉秒和纳秒，得到"当前分钟"，与任务的 HH:mm 精确匹配
            // （5 秒轮询 + remindedToday 去重：整分钟内只会触发一次）
            LocalTime now = LocalTime.now().withSecond(0).withNano(0);

            for (DailyTask task : config.getTasks()) {
                if (!task.isEnabled()) continue;

                // === 开始时间提醒 ===
                if (!remindedStartToday.contains(task.getId())) {
                    LocalTime start = task.getStartTime();
                    if (start != null && now.equals(start)) {
                        remindedStartToday.add(task.getId());
                        String text = (task.getRemindText() != null && !task.getRemindText().isBlank())
                                ? task.getRemindText()
                                : "⏰ 该开始「" + task.getContent() + "」了哦~";
                        triggerRemind(text);
                    }
                }

                // === 结束时间提醒 ===
                if (!remindedEndToday.contains(task.getId())) {
                    LocalTime end = task.getEndTime();
                    if (end != null && now.equals(end)) {
                        remindedEndToday.add(task.getId());
                        String text = (task.getEndRemindText() != null && !task.getEndRemindText().isBlank())
                                ? task.getEndRemindText()
                                : "✅ 「" + task.getContent() + "」时间段结束~ 休息一下吧！";
                        triggerRemind(text);
                    }
                }
            }

            // 每天凌晨重置
            if (now.equals(LocalTime.of(0, 0))) {
                remindedStartToday.clear();
                remindedEndToday.clear();
                cancelRepeat();
            }
        } catch (Exception e) {
            System.err.println("[Remind] Error: " + e.getMessage());
        }
    }

    private void triggerRemind(String text) {
        // 先播放柔和提示音，稍后用温柔女声读出提醒内容
        SoundService.playReminder();
        VoiceService.speak(text);
        pendingRemindText = text;
        pendingConfirmed = false;

        // 弹窗
        SwingUtilities.invokeLater(() -> {
            if (onRemind != null) {
                onRemind.accept(text, () -> {
                    pendingConfirmed = true;
                    cancelRepeat();
                });
            }
        });

        // 不管配置如何，5秒后如果未确认就重复提醒
        cancelRepeat();
        repeatFuture = scheduler.scheduleAtFixedRate(() -> {
            if (pendingConfirmed) {
                cancelRepeat();
                return;
            }
            SoundService.playReminder();
            VoiceService.speak(pendingRemindText);
            SwingUtilities.invokeLater(() -> {
                if (onRemind != null && !pendingConfirmed) {
                    onRemind.accept(pendingRemindText + "\n[未确认，再次提醒]", () -> {
                        pendingConfirmed = true;
                        cancelRepeat();
                    });
                }
            });
        }, 5, 5, TimeUnit.SECONDS);
    }
}
