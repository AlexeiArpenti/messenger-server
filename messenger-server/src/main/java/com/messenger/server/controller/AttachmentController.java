
package com.messenger.server.controller;

import com.messenger.server.dto.AttachmentDownload;
import com.messenger.server.dto.AttachmentResponse;
import com.messenger.server.entity.Attachment;
import com.messenger.server.entity.User;
import com.messenger.server.repository.UserRepository;
import com.messenger.server.service.AttachmentService;
import java.util.Map;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;


@RestController
@RequestMapping("/api/chats")
public class AttachmentController {

    private final AttachmentService attachmentService;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public AttachmentController(
            AttachmentService attachmentService,
            UserRepository userRepository,
            SimpMessagingTemplate messagingTemplate
    ) {
        this.attachmentService = attachmentService;
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
    }

    @PostMapping("/{chatId}/messages/{messageId}/attachments")
    public ResponseEntity<AttachmentResponse> uploadFile(
            @PathVariable Long chatId,
            @PathVariable Long messageId,
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) {
        User user = getCurrentUser(authentication);

        // Сохраняем файл на сервере
        Attachment attachment = attachmentService.uploadFile(
                chatId,
                messageId,
                user.getId(),
                file
        );

        AttachmentResponse attachmentResponse =
                new AttachmentResponse(attachment);

        // Уведомляем участников чата о новом вложении
        Map<String, Object> event = Map.of(
                "type", "ATTACHMENT",
                "chatId", chatId,
                "messageId", messageId,
                "attachment", attachmentResponse
        );

        messagingTemplate.convertAndSend(
                (String) ("/topic/chats/" + chatId),
                (Object) event
        );

        return ResponseEntity.ok(attachmentResponse);
    }

    @GetMapping("/{chatId}/attachments/{attachmentId}")
    public ResponseEntity<Resource> downloadFile(
            @PathVariable Long chatId,
            @PathVariable Long attachmentId,
            Authentication authentication
    ) {
        User user = getCurrentUser(authentication);

        AttachmentDownload download = attachmentService.downloadFile(
                chatId,
                attachmentId,
                user.getId()
        );

        String encodedFileName = URLEncoder.encode(
                download.fileName(),
                StandardCharsets.UTF_8
        ).replace("+", "%20");

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename*=UTF-8''" + encodedFileName
                )
                .body(download.resource());
    }

    private User getCurrentUser(Authentication authentication) {

        if (authentication == null || !authentication.isAuthenticated()) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Необходима авторизация"
            );
        }

        return userRepository.findByUsername(authentication.getName())
                .orElseThrow(() ->
                        new org.springframework.web.server.ResponseStatusException(
                                org.springframework.http.HttpStatus.NOT_FOUND,
                                "Пользователь не найден"
                        )
                );
    }
}
