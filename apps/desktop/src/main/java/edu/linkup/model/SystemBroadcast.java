package edu.linkup.model;

import java.time.LocalDateTime;

public class SystemBroadcast {
    private String id;
    private String title;
    private String content;
    private String type; // 'INFO', 'WARNING', 'UPDATE'
    private LocalDateTime createdAt;

    public SystemBroadcast(String id, String title, String content, String type, LocalDateTime createdAt) {
        this.id = id;
        this.title = title;
        this.content = content;
        this.type = type;
        this.createdAt = createdAt;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public String getType() { return type; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}