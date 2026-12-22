
package com.messenger.server.service;

import com.messenger.server.dto.AttachmentDownload;
import com.messenger.server.entity.Attachment;
import com.messenger.server.entity.Message;
import com.messenger.server.repository.AttachmentRepository;
import com.messenger.server.repository.ChatMemberRepository;
import com.messenger.server.repository.MessageRepository;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

@Service
public class AttachmentService {

    private static final long MAX_FILE_SIZE = 100L * 1024 * 1024;

    private final AttachmentRepository attachmentRepository;
    private final ChatMemberRepository chatMemberRepository;
    private final MessageRepository messageRepository;

    private final Path storageDirectory;

    public AttachmentService(
            AttachmentRepository attachmentRepository,
            ChatMemberRepository chatMemberRepository,
            MessageRepository messageRepository,
            @Value("${messenger.storage.upload-dir:uploads}") String uploadDir
    ) {
        this.attachmentRepository = attachmentRepository;
        this.chatMemberRepository = chatMemberRepository;
        this.messageRepository = messageRepository;

        this.storageDirectory = Paths.get(uploadDir)
                .toAbsolutePath()
                .normalize();
    }

    @Transactional
    public Attachment uploadFile(
            Long chatId,
            Long messageId,
            Long userId,
            MultipartFile file
    ) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Файл пустой"
            );
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "Максимальный размер файла — 100 МБ"
            );
        }

        if (!chatMemberRepository.existsByChatIdAndUserId(chatId, userId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Вы не состоите в этом чате"
            );
        }

        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Сообщение не найдено"
                ));

        if (!message.getChat().getId().equals(chatId)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Сообщение не принадлежит этому чату"
            );
        }

        if (!message.getSender().getId().equals(userId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Можно прикреплять файлы только к своим сообщениям"
            );
        }

        String originalName = file.getOriginalFilename();

        if (originalName == null || originalName.isBlank()) {
            originalName = "file";
        }

        originalName = originalName.replace('\\', '/');
        originalName = originalName.substring(
                originalName.lastIndexOf('/') + 1
        );

        String storedFileName = UUID.randomUUID().toString();

        Path targetPath = storageDirectory
                .resolve(storedFileName)
                .normalize();

        if (!targetPath.startsWith(storageDirectory)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Некорректное имя файла"
            );
        }

        String contentType = file.getContentType();

        if (contentType == null || contentType.isBlank()) {
            contentType = "application/octet-stream";
        }

        try {
            Files.createDirectories(storageDirectory);
            Files.copy(file.getInputStream(), targetPath);

            Attachment attachment = new Attachment(
                    message,
                    originalName,
                    storedFileName,
                    contentType,
                    file.getSize(),
                    targetPath.toString()
            );

            return attachmentRepository.save(attachment);

        } catch (IOException | RuntimeException e) {

            try {
                Files.deleteIfExists(targetPath);
            } catch (IOException ignored) {
            }

            if (e instanceof ResponseStatusException exception) {
                throw exception;
            }

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Не удалось сохранить файл"
            );
        }
    }

    @Transactional(readOnly = true)
    public AttachmentDownload downloadFile(
            Long chatId,
            Long attachmentId,
            Long userId
    ) {
        if (!chatMemberRepository.existsByChatIdAndUserId(chatId, userId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Вы не состоите в этом чате"
            );
        }

        Attachment attachment = attachmentRepository
                .findByIdAndMessageChatId(attachmentId, chatId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Файл не найден"
                ));

        try {
            Path path = Paths.get(attachment.getFilePath())
                    .toAbsolutePath()
                    .normalize();

            if (!Files.isRegularFile(path) ||
                    !path.startsWith(storageDirectory)) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Файл отсутствует на сервере"
                );
            }

            Resource resource = new UrlResource(path.toUri());

            if (!resource.exists() || !resource.isReadable()) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Файл недоступен"
                );
            }

            return new AttachmentDownload(
                    resource,
                    attachment.getFileName(),
                    attachment.getContentType()
            );

        } catch (IOException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Ошибка чтения файла"
            );
        }
    }

    public void deleteFilesAfterCommit(List<String> filePaths) {

        if (filePaths == null || filePaths.isEmpty()) {
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {

                    @Override
                    public void afterCommit() {

                        for (String filePath : filePaths) {
                            try {
                                Path path = Paths.get(filePath)
                                        .toAbsolutePath()
                                        .normalize();

                                // Запрещаем удаление файлов за пределами uploads
                                if (path.startsWith(storageDirectory)) {
                                    Files.deleteIfExists(path);
                                }

                            } catch (IOException | RuntimeException e) {
                                System.err.println(
                                        "Не удалось удалить вложение: "
                                                + filePath
                                                + ". Причина: "
                                                + e.getMessage()
                                );
                            }
                        }
                    }
                }
        );
    }
}
