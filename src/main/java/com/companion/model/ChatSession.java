package com.companion.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 一次AI对话会话 — 包含消息列表、标题、创建时间
 */
public class ChatSession {
    private String id;
    private String title;               // 用户可自定义标题
    private List<ChatMessage> messages = new ArrayList<>();
    private String createdAt;

    public ChatSession() {}

    public ChatSession(String title) {
        this.id = UUID.randomUUID().toString().substring(0, 8);
        this.title = title;
        this.createdAt = LocalDateTime.now().toString();
    }

    // region Getters & Setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public List<ChatMessage> getMessages() { return messages; }
    public void setMessages(List<ChatMessage> messages) { this.messages = messages; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    // endregion

    /** 根据第一条用户消息自动生成标题 */
    public void autoTitle() {
        if (messages != null && !messages.isEmpty()) {
            for (ChatMessage m : messages) {
                if (m.getRole() == ChatMessage.Role.USER) {
                    String content = m.getContent();
                    this.title = content.length() > 20 ? content.substring(0, 20) + "..." : content;
                    return;
                }
            }
        }
    }
}
