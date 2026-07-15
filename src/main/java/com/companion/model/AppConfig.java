package com.companion.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 应用总配置 — 序列化到 JSON 文件
 */
public class AppConfig {
    private List<DailyTask> tasks = new ArrayList<>();
    private List<AiProviderConfig> aiProviders = new ArrayList<>();
    private int activeAiProviderIndex = 0;
    private int remindIntervalSeconds = 30;     // 轮询间隔
    private boolean remindEnabled = true;
    private boolean repeatRemind = false;       // 用户未点确认时是否重复通知
    private int repeatRemindIntervalSec = 5;    // 重复通知间隔
    private String soundPreset = "SOFT_CHIME";   // 提示音预设
    private String customSoundPath = null;        // 自定义音频路径
    private String backgroundImagePath = null;    // 自定义背景图路径

    // ===== 语音播报（Windows 系统女声） =====
    private boolean voiceEnabled = true;                       // 提醒时是否朗读文案
    private String voiceName = "Microsoft Huihui Desktop";     // 选用的语音（中文女声）
    private int voiceRate = -1;                                // 语速 -10..10，越小越慢越温柔
    private int voiceVolume = 100;                             // 音量 0..100

    // ===== 桌宠（最小化形态） =====
    private boolean mascotEnabled = true;         // 最小化时是否缩成桌宠
    private String mascotImagePath = null;        // 自定义形象图（透明 PNG），为空用内置萌宠
    private int mascotSize = 128;                 // 桌宠显示尺寸（像素）

    // ===== AI 对话历史 =====
    private String activeChatId = "";           // 当前活跃的对话ID
    private Map<String, ChatSession> chatSessions = new LinkedHashMap<>();

    // region Getters & Setters
    public List<DailyTask> getTasks() { return tasks; }
    public void setTasks(List<DailyTask> tasks) { this.tasks = tasks; }

    public List<AiProviderConfig> getAiProviders() { return aiProviders; }
    public void setAiProviders(List<AiProviderConfig> aiProviders) { this.aiProviders = aiProviders; }

    public int getActiveAiProviderIndex() { return activeAiProviderIndex; }
    public void setActiveAiProviderIndex(int activeAiProviderIndex) { this.activeAiProviderIndex = activeAiProviderIndex; }

    public int getRemindIntervalSeconds() { return remindIntervalSeconds; }
    public void setRemindIntervalSeconds(int remindIntervalSeconds) { this.remindIntervalSeconds = remindIntervalSeconds; }

    public boolean isRemindEnabled() { return remindEnabled; }
    public void setRemindEnabled(boolean remindEnabled) { this.remindEnabled = remindEnabled; }

    public boolean isRepeatRemind() { return repeatRemind; }
    public void setRepeatRemind(boolean repeatRemind) { this.repeatRemind = repeatRemind; }

    public int getRepeatRemindIntervalSec() { return repeatRemindIntervalSec; }
    public void setRepeatRemindIntervalSec(int repeatRemindIntervalSec) { this.repeatRemindIntervalSec = repeatRemindIntervalSec; }

    public String getSoundPreset() { return soundPreset; }
    public void setSoundPreset(String soundPreset) { this.soundPreset = soundPreset; }

    public String getCustomSoundPath() { return customSoundPath; }
    public void setCustomSoundPath(String customSoundPath) { this.customSoundPath = customSoundPath; }

    public String getBackgroundImagePath() { return backgroundImagePath; }
    public void setBackgroundImagePath(String backgroundImagePath) { this.backgroundImagePath = backgroundImagePath; }

    public boolean isVoiceEnabled() { return voiceEnabled; }
    public void setVoiceEnabled(boolean voiceEnabled) { this.voiceEnabled = voiceEnabled; }

    public String getVoiceName() { return voiceName; }
    public void setVoiceName(String voiceName) { this.voiceName = voiceName; }

    public int getVoiceRate() { return voiceRate; }
    public void setVoiceRate(int voiceRate) { this.voiceRate = voiceRate; }

    public int getVoiceVolume() { return voiceVolume; }
    public void setVoiceVolume(int voiceVolume) { this.voiceVolume = voiceVolume; }

    public boolean isMascotEnabled() { return mascotEnabled; }
    public void setMascotEnabled(boolean mascotEnabled) { this.mascotEnabled = mascotEnabled; }

    public String getMascotImagePath() { return mascotImagePath; }
    public void setMascotImagePath(String mascotImagePath) { this.mascotImagePath = mascotImagePath; }

    public int getMascotSize() { return mascotSize; }
    public void setMascotSize(int mascotSize) { this.mascotSize = mascotSize; }

    public String getActiveChatId() { return activeChatId; }
    public void setActiveChatId(String activeChatId) { this.activeChatId = activeChatId; }

    public Map<String, ChatSession> getChatSessions() { return chatSessions; }
    public void setChatSessions(Map<String, ChatSession> chatSessions) { this.chatSessions = chatSessions; }
    // endregion

    public AiProviderConfig getActiveAiProvider() {
        if (aiProviders.isEmpty() || activeAiProviderIndex >= aiProviders.size()) return null;
        return aiProviders.get(activeAiProviderIndex);
    }

    /** 获取或创建活跃对话 */
    public ChatSession getOrCreateActiveSession() {
        if (activeChatId == null || activeChatId.isEmpty() || !chatSessions.containsKey(activeChatId)) {
            ChatSession newSession = new ChatSession("新对话");
            activeChatId = newSession.getId();
            chatSessions.put(activeChatId, newSession);
        }
        return chatSessions.get(activeChatId);
    }

    public List<ChatMessage> getActiveChatHistory() {
        ChatSession s = getOrCreateActiveSession();
        if (s.getMessages() == null) s.setMessages(new ArrayList<>());
        return s.getMessages();
    }
}
