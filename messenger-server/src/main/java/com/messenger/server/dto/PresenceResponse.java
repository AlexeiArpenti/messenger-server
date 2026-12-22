package com.messenger.server.dto;

public class PresenceResponse {

    private Long userId;
    private String username;
    private String status;

    public PresenceResponse(Long userId, String username, String status) {
        this.userId = userId;
        this.username = username;
        this.status = status;
    }

    public Long getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getStatus() {
        return status;
    }
}