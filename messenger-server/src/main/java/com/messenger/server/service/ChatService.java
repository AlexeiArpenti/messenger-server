
package com.messenger.server.service;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.messenger.server.entity.Chat;
import com.messenger.server.entity.ChatMember;
import com.messenger.server.entity.ChatType;
import com.messenger.server.entity.User;
import com.messenger.server.entity.HiddenChat;
import com.messenger.server.repository.HiddenChatRepository;
import org.springframework.transaction.annotation.Transactional;
import java.util.Set;
import java.util.stream.Collectors;
import com.messenger.server.repository.ChatRepository;
import com.messenger.server.repository.ChatMemberRepository;
import com.messenger.server.repository.UserRepository;
import org.springframework.stereotype.Service;
import java.util.List;
import com.messenger.server.entity.Message;
import com.messenger.server.entity.Attachment;
import com.messenger.server.repository.MessageRepository;
import com.messenger.server.repository.MessageReadRepository;
import com.messenger.server.repository.AttachmentRepository;
import com.messenger.server.service.AttachmentService;


@Service
public class ChatService {

    private final ChatRepository chatRepository;
    private final ChatMemberRepository chatMemberRepository;
    private final UserRepository userRepository;
    private final HiddenChatRepository hiddenChatRepository;
    private final MessageRepository messageRepository;
    private final MessageReadRepository messageReadRepository;
    private final AttachmentRepository attachmentRepository;
    private final AttachmentService attachmentService;
    public ChatService(
            ChatRepository chatRepository,
            ChatMemberRepository chatMemberRepository,
            UserRepository userRepository,
            HiddenChatRepository hiddenChatRepository,
            MessageRepository messageRepository,
            MessageReadRepository messageReadRepository,
            AttachmentRepository attachmentRepository,
            AttachmentService attachmentService)
    {
        this.chatRepository = chatRepository;
        this.chatMemberRepository = chatMemberRepository;
        this.userRepository = userRepository;
        this.hiddenChatRepository = hiddenChatRepository;
        this.messageRepository = messageRepository;
        this.messageReadRepository = messageReadRepository;
        this.attachmentRepository = attachmentRepository;
        this.attachmentService = attachmentService;
    }

    // Создание личного чата
    @Transactional
    public Chat createPrivateChat(Long firstUserId, Long secondUserId) {

        if (firstUserId.equals(secondUserId)) {
            throw new IllegalArgumentException(
                    "Нельзя создать личный чат с самим собой"
            );
        }

        User firstUser = userRepository.findByIdForUpdate(
                Math.min(firstUserId, secondUserId)
        ).orElseThrow(() ->
                new IllegalArgumentException("Пользователь не найден")
        );

        User secondUser = userRepository.findById(
                Math.max(firstUserId, secondUserId)
        ).orElseThrow(() ->
                new IllegalArgumentException("Пользователь не найден")
        );
        // Проверяем, существует ли уже личный чат между пользователями.
        List<Long> existingChats =
                chatMemberRepository.findPrivateChatIds(firstUserId, secondUserId);

        if (!existingChats.isEmpty()) {
            Chat existingChat = chatRepository.findById(existingChats.get(0))
                    .orElseThrow(() ->
                            new IllegalStateException("Существующий чат не найден")
                    );

            return existingChat;
        }

        Chat chat = new Chat(null, ChatType.PRIVATE);
        chat = chatRepository.save(chat);

        chatMemberRepository.save(new ChatMember(chat, firstUser));
        chatMemberRepository.save(new ChatMember(chat, secondUser));

        return chat;
    }

    // Создание группового чата
    @Transactional
    public Chat createGroupChat(String name, Long creatorId, List<Long> memberIds) {

        User creator = userRepository.findById(creatorId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Создатель не найден")
                );

        Chat chat = new Chat(name, ChatType.GROUP);
        chat = chatRepository.save(chat);

        // Создатель автоматически становится участником
        chatMemberRepository.save(new ChatMember(chat, creator));

        for (Long memberId : memberIds) {

            if (memberId.equals(creatorId)) {
                continue;
            }

            User user = userRepository.findById(memberId)
                    .orElseThrow(() ->
                            new IllegalArgumentException(
                                    "Пользователь с ID " + memberId + " не найден"
                            )
                    );

            chatMemberRepository.save(new ChatMember(chat, user));
        }

        return chat;
    }

    // Добавление участников в существующую группу
    @Transactional
    public Chat addMembersToGroup(
            Long chatId,
            Long currentUserId,
            List<Long> memberIds
    ) {

        Chat chat = chatRepository.findById(chatId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Чат не найден"
                ));

        // Проверяем, что это групповая переписка
        if (chat.getType() != ChatType.GROUP) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Участников можно добавлять только в группу"
            );
        }

        // Проверяем, что приглашающий состоит в группе
        if (!chatMemberRepository.existsByChatIdAndUserId(
                chatId, currentUserId)) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Вы не состоите в этой группе"
            );
        }

        if (memberIds == null) {
            return chat;
        }

        for (Long memberId : memberIds.stream().distinct().toList()) {

            if (memberId == null) {
                continue;
            }

            // Не добавляем повторно существующих участников
            if (chatMemberRepository.existsByChatIdAndUserId(
                    chatId, memberId)) {
                continue;
            }

            User user = userRepository.findById(memberId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "Пользователь с ID " + memberId + " не найден"
                    ));

            chatMemberRepository.save(new ChatMember(chat, user));
        }

        return chat;
    }

    // Получение всех чатов пользователя
    @Transactional(readOnly = true)
    public List<Chat> getUserChats(Long userId) {
        List<ChatMember> memberships = chatMemberRepository.findByUserId(userId);

        Set<Long> hiddenChatIds = hiddenChatRepository.findByUserId(userId)
                .stream()
                .map(hiddenChat -> hiddenChat.getChat().getId())
                .collect(Collectors.toSet());

        return memberships.stream()
                .map(ChatMember::getChat)
                .filter(chat -> !hiddenChatIds.contains(chat.getId()))
                .toList();
    }

    // Получение участников чата
    @Transactional(readOnly = true)
    public List<ChatMember> getChatMembers(Long chatId) {

        if (!chatRepository.existsById(chatId)) {
            throw new IllegalArgumentException("Чат не найден");
        }

        return chatMemberRepository.findByChatId(chatId);
    }

    @Transactional
    public void hideChat(Long chatId, Long userId) {

        ChatMember member = chatMemberRepository
                .findByChatIdAndUserId(chatId, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Chat not found"
                ));

        var hiddenChat = hiddenChatRepository
                .findByChatIdAndUserId(chatId, userId);

        if (hiddenChat.isPresent()) {
            return;
        }

        Chat chat = chatRepository.findById(chatId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Chat not found"
                ));

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found"
                ));

        // Запоминаем момент, начиная с которого история будет видна.
        member.setVisibleFrom(LocalDateTime.now());
        chatMemberRepository.save(member);

        hiddenChatRepository.save(new HiddenChat(chat, user));
    }


    @Transactional
    public void restoreChat(Long chatId, Long userId) {

        if (!chatMemberRepository.existsByChatIdAndUserId(chatId, userId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not a member of this chat"
            );
        }

        hiddenChatRepository.deleteByChatIdAndUserId(chatId, userId);
    }

    // Получение отображаемого имени чата для конкретного пользователя
    @Transactional(readOnly = true)
    public String getChatDisplayName(Chat chat, Long userId) {

        if (chat.getType() == ChatType.GROUP) {
            return chat.getName();
        }

        return chatMemberRepository.findByChatId(chat.getId())
                .stream()
                .map(ChatMember::getUser)
                .filter(user -> !user.getId().equals(userId))
                .map(User::getUsername)
                .findFirst()
                .orElse("Личный чат");
    }

    @Transactional
    public void deleteChatForEveryone(Long chatId, Long userId) {

        // Проверяем существование чата
        Chat chat = chatRepository.findById(chatId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Чат не найден"
                ));

        // Проверяем, что пользователь состоит в чате
        if (!chatMemberRepository.existsByChatIdAndUserId(chatId, userId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Вы не состоите в этом чате"
            );
        }

        // Получаем все сообщения чата
        List<Message> messages =
                messageRepository.findByChatIdOrderByCreatedAtAsc(chatId);

        List<Long> messageIds = messages.stream()
                .map(Message::getId)
                .toList();

        // Получаем все вложения
        List<Attachment> attachments = messageIds.isEmpty()
                ? List.of()
                : attachmentRepository.findByMessageIdIn(messageIds);

        // Сохраняем пути физических файлов
        List<String> filePaths = attachments.stream()
                .map(Attachment::getFilePath)
                .toList();

        // Регистрируем удаление файлов после успешного коммита
        attachmentService.deleteFilesAfterCommit(filePaths);

        // Удаляем записи о вложениях
        attachmentRepository.deleteAll(attachments);

        // Удаляем отметки о прочтении
        if (!messageIds.isEmpty()) {
            messageReadRepository.deleteByMessageIdIn(messageIds);
        }

        // Убираем ссылки на сообщения-ответы
        messageRepository.clearReplyReferencesByChatId(chatId);

        // Удаляем сообщения
        messageRepository.deleteByChatId(chatId);

        // Удаляем участников чата
        chatMemberRepository.deleteByChatId(chatId);

        // Удаляем скрытия чата
        hiddenChatRepository.deleteByChatId(chatId);

        // Удаляем сам чат
        chatRepository.delete(chat);
    }
}
