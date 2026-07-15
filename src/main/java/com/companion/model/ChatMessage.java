package com.companion.model;

/**
 * AI 对话消息
 */
public class ChatMessage {
    public enum Role { USER, ASSISTANT, SYSTEM, ERROR }

    private Role role;
    private String content;
    private long timestamp;

    public ChatMessage() {}

    public ChatMessage(Role role, String content) {
        this.role = role;
        this.content = content;
        this.timestamp = System.currentTimeMillis();
    }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
}
