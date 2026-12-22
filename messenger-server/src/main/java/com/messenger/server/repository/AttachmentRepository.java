
package com.messenger.server.repository;

import com.messenger.server.entity.Attachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AttachmentRepository extends JpaRepository<Attachment, Long> {

    List<Attachment> findByMessageId(Long messageId);

    Optional<Attachment> findByIdAndMessageChatId(Long id, Long chatId);

    List<Attachment> findByMessageIdIn(List<Long> messageIds);
}
