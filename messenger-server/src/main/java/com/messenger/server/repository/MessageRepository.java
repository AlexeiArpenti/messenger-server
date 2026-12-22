
package com.messenger.server.repository;

import com.messenger.server.entity.Message;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface MessageRepository extends JpaRepository<Message, Long> {

    List<Message> findByChatIdOrderByCreatedAtAsc(Long chatId);

    List<Message> findBySenderId(Long senderId);

    List<Message> findByChatIdAndSenderIdNotOrderByCreatedAtAsc(
            Long chatId,
            Long senderId
    );

    List<Message> findByChatIdAndCreatedAtGreaterThanEqualOrderByCreatedAtAsc(
            Long chatId,
            LocalDateTime visibleFrom
    );
    @Modifying
    @Query("""
    UPDATE Message m
    SET m.replyToMessage = NULL
    WHERE m.chat.id = :chatId
""")
    void clearReplyReferencesByChatId(@Param("chatId") Long chatId);

    void deleteByChatId(Long chatId);
}
