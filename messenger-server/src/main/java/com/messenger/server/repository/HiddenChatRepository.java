
package com.messenger.server.repository;

import com.messenger.server.entity.HiddenChat;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HiddenChatRepository
        extends JpaRepository<HiddenChat, Long> {

    boolean existsByChatIdAndUserId(Long chatId, Long userId);

    Optional<HiddenChat> findByChatIdAndUserId(
            Long chatId,
            Long userId
    );

    List<HiddenChat> findByUserId(Long userId);

    void deleteByChatId(Long chatId);
    void deleteByChatIdAndUserId(Long chatId, Long userId);
}
