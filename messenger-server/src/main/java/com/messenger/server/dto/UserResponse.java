
package com.messenger.server.dto;

import com.messenger.server.entity.User;

public class UserResponse {

    private Long id;
    private String username;
    private String email;
    private String status;

    public UserResponse(User user, String status) {
        this.id = user.getId();
        this.username = user.getUsername();
        this.email = user.getEmail();
        this.status = status;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getStatus() {
        return status;
    }
}
