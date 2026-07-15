package com.companion.model;

import java.time.LocalTime;

/**
 * 每日任务 — 时间段表格中的一行
 */
public class DailyTask {
    private int id;
    private LocalTime startTime;
    private LocalTime endTime;
    private String content;         // 事项描述
    private String remindText;      // 开始提醒文案，如"该开始写作业了~"
    private String endRemindText;   // 结束提醒文案，如"辛苦啦，休息一下~"（留空则用默认）
    private boolean enabled;
    private String tag;             // 标签：工作/学习/休息/运动/娱乐

    public DailyTask() {}

    public DailyTask(int id, LocalTime startTime, LocalTime endTime,
                     String content, String remindText, boolean enabled, String tag) {
        this.id = id;
        this.startTime = startTime;
        this.endTime = endTime;
        this.content = content;
        this.remindText = remindText;
        this.enabled = enabled;
        this.tag = tag;
    }

    // region Getters & Setters
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }

    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getRemindText() { return remindText; }
    public void setRemindText(String remindText) { this.remindText = remindText; }

    public String getEndRemindText() { return endRemindText; }
    public void setEndRemindText(String endRemindText) { this.endRemindText = endRemindText; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getTag() { return tag; }
    public void setTag(String tag) { this.tag = tag; }
    // endregion

    @Override
    public String toString() {
        return String.format("%s-%s %s [%s]", startTime, endTime, content, tag);
    }
}
