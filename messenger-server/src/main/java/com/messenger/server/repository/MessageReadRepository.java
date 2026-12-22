
package com.messenger.server.repository;

import com.messenger.server.entity.MessageRead;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface MessageReadRepository
        extends JpaRepository<MessageRead, Long> {

    // Проверяет, прочитал ли пользователь сообщение
    boolean existsByMessageIdAndUserId(Long messageId, Long userId);

    boolean existsByMessageIdAndUserIdNot(Long messageId, Long userId);

    // Получает все отметки о прочтении конкретного сообщения
    List<MessageRead> findByMessageId(Long messageId);

    // Получает все прочитанные сообщения пользователя
    List<MessageRead> findByUserId(Long userId);

    void deleteByMessageId(Long messageId);

    // Получает количество прочитанных сообщений пользователя
    long countByUserId(Long userId);

    @Query("""
    SELECT COUNT(m)
    FROM Message m
    WHERE m.chat.id = :chatId
      AND m.sender.id <> :userId
      AND NOT EXISTS (
          SELECT mr.id
          FROM MessageRead mr
          WHERE mr.message.id = m.id
            AND mr.user.id = :userId
      )
    """)
    long countUnreadMessages(
            @Param("chatId") Long chatId,
            @Param("userId") Long userId
    );

    void deleteByMessageIdIn(List<Long> messageIds);
}
