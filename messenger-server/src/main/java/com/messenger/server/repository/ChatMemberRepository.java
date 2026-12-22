
package com.messenger.server.repository;

import com.messenger.server.entity.ChatMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
public interface ChatMemberRepository extends JpaRepository<ChatMember, Long> {

    Optional<ChatMember> findByChatIdAndUserId(
            Long chatId,
            Long userId
    );

    List<ChatMember> findByUserId(Long userId);

    List<ChatMember> findByChatId(Long chatId);

    boolean existsByChatIdAndUserId(Long chatId, Long userId);

    @Query("""
    SELECT cm1.chat.id
    FROM ChatMember cm1
    JOIN ChatMember cm2 ON cm1.chat.id = cm2.chat.id
    WHERE cm1.user.id = :firstUserId
      AND cm2.user.id = :secondUserId
      AND cm1.chat.type = com.messenger.server.entity.ChatType.PRIVATE
""")
    List<Long> findPrivateChatIds(
            @Param("firstUserId") Long firstUserId,
            @Param("secondUserId") Long secondUserId
    );

    void deleteByChatId(Long chatId);

}
