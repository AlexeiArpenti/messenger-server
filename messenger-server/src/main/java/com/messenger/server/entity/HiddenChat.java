
package com.messenger.server.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "hidden_chats",
        uniqueConstraints = {
                @UniqueConstraint(columnNames = {"chat_id", "user_id"})
        }
)
public class HiddenChat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chat_id", nullable = false)
    private Chat chat;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "hidden_at", nullable = false)
    private LocalDateTime hiddenAt;

    public HiddenChat() {
    }

    public HiddenChat(Chat chat, User user) {
        this.chat = chat;
        this.user = user;
        this.hiddenAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Chat getChat() {
        return chat;
    }

    public User getUser() {
        return user;
    }

    public LocalDateTime getHiddenAt() {
        return hiddenAt;
    }
}
