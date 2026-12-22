
package com.messenger.server.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "message_reads",
        uniqueConstraints = {
                @UniqueConstraint(
                        columnNames = {"message_id", "user_id"}
                )
        }
)
public class MessageRead {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false)
    private Message message;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private LocalDateTime readAt;

    public MessageRead() {
    }

    public MessageRead(Message message, User user) {
        this.message = message;
        this.user = user;
        this.readAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Message getMessage() {
        return message;
    }

    public User getUser() {
        return user;
    }

    public LocalDateTime getReadAt() {
        return readAt;
    }
}
