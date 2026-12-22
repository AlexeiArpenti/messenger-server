package com.messenger.server.service;

import com.messenger.server.dto.AttachmentDownload;
import com.messenger.server.entity.Attachment;
import com.messenger.server.entity.Message;
import com.messenger.server.repository.AttachmentRepository;
import com.messenger.server.repository.ChatMemberRepository;
import com.messenger.server.repository.MessageRepository;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@Service
public class AttachmentService {

    private static final long MAX_FILE_SIZE = 50L * 1024 * 1024;

    private final AttachmentRepository attachmentRepository;
    private final ChatMemberRepository chatMemberRepository;
    private final MessageRepository messageRepository;
    private final SupabaseStorageService supabaseStorageService;

    public AttachmentService(
            AttachmentRepository attachmentRepository,
            ChatMemberRepository chatMemberRepository,
            MessageRepository messageRepository,
            SupabaseStorageService supabaseStorageService
    ) {
        this.attachmentRepository = attachmentRepository;
        this.chatMemberRepository = chatMemberRepository;
        this.messageRepository = messageRepository;
        this.supabaseStorageService = supabaseStorageService;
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
                    "Максимальный размер файла — 50 МБ"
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

        String contentType = file.getContentType();

        if (contentType == null || contentType.isBlank()) {
            contentType = "application/octet-stream";
        }

        boolean uploaded = false;

        try {
            byte[] fileData = file.getBytes();

            // Загружаем файл в Supabase.
            supabaseStorageService.uploadFile(
                    storedFileName,
                    fileData,
                    contentType
            );

            uploaded = true;

            // В PostgreSQL сохраняем UUID объекта, а не локальный путь.
            Attachment attachment = new Attachment(
                    message,
                    originalName,
                    storedFileName,
                    contentType,
                    file.getSize(),
                    storedFileName
            );

            // saveAndFlush позволяет обнаружить ошибки БД до выхода из метода.
            return attachmentRepository.saveAndFlush(attachment);

        } catch (Exception e) {

            // Если запись в БД не удалась, удаляем уже загруженный файл.
            if (uploaded) {
                try {
                    supabaseStorageService.deleteFile(storedFileName);
                } catch (Exception deleteException) {
                    System.err.println(
                            "Не удалось удалить файл после ошибки сохранения: "
                                    + storedFileName
                    );
                }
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

        String storedFileName = attachment.getFilePath();

        // Старые локальные пути не являются объектами Supabase.
        if (!isValidObjectName(storedFileName)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Это старое вложение не хранится в облачном хранилище"
            );
        }

        try {
            byte[] fileData = supabaseStorageService.downloadFile(
                    storedFileName
            );

            Resource resource = new ByteArrayResource(fileData);

            return new AttachmentDownload(
                    resource,
                    attachment.getFileName(),
                    attachment.getContentType()
            );

        } catch (Exception e) {

            if (e instanceof ResponseStatusException exception) {
                throw exception;
            }

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Ошибка скачивания файла из облачного хранилища"
            );
        }
    }

    /**
     * Удаляет файлы только после успешного завершения транзакции БД.
     */
    public void deleteFilesAfterCommit(List<String> filePaths) {

        if (filePaths == null || filePaths.isEmpty()) {
            return;
        }

        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException(
                    "Удаление вложений должно выполняться внутри транзакции"
            );
        }

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {

                    @Override
                    public void afterCommit() {

                        for (String filePath : filePaths) {

                            // Пропускаем старые локальные пути.
                            if (!isValidObjectName(filePath)) {
                                continue;
                            }

                            try {
                                supabaseStorageService.deleteFile(filePath);

                            } catch (Exception e) {
                                System.err.println(
                                        "Не удалось удалить вложение из Supabase: "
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

    /**
     * Проверяет, что имя объекта является UUID.
     */
    private boolean isValidObjectName(String objectName) {

        if (objectName == null || objectName.isBlank()) {
            return false;
        }

        try {
            UUID.fromString(objectName);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}