package com.messenger.server.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Service
public class SupabaseStorageService {

    private final RestClient restClient;
    private final String secretKey;
    private final String bucket;

    public SupabaseStorageService(
            RestClient.Builder restClientBuilder,
            @Value("${supabase.url}") String supabaseUrl,
            @Value("${supabase.secret-key}") String secretKey,
            @Value("${supabase.bucket}") String bucket
    ) {
        this.restClient = restClientBuilder
                .baseUrl(supabaseUrl.replaceAll("/+$", ""))
                .build();

        this.secretKey = secretKey;
        this.bucket = bucket;
    }

    /**
     * Загрузка файла в Supabase Storage.
     */
    public void uploadFile(
            String objectPath,
            byte[] fileData,
            String contentType
    ) {
        validateObjectPath(objectPath);

        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;

        if (contentType != null && !contentType.isBlank()) {
            mediaType = MediaType.parseMediaType(contentType);
        }

        restClient.post()
                .uri("/storage/v1/object/{bucket}/{path}", bucket, objectPath)
                .header("apikey", secretKey)
                .header("Authorization", "Bearer " + secretKey)
                .header("x-upsert", "false")
                .contentType(mediaType)
                .body(fileData)
                .retrieve()
                .toBodilessEntity();
    }

    /**
     * Скачивание файла из Supabase Storage.
     */
    public byte[] downloadFile(String objectPath) {
        validateObjectPath(objectPath);

        byte[] result = restClient.get()
                .uri("/storage/v1/object/{bucket}/{path}", bucket, objectPath)
                .header("apikey", secretKey)
                .header("Authorization", "Bearer " + secretKey)
                .retrieve()
                .body(byte[].class);

        if (result == null) {
            throw new IllegalStateException(
                    "Supabase вернул пустой ответ при скачивании файла"
            );
        }

        return result;
    }

    /**
     * Удаление файла из Supabase Storage.
     */
    public void deleteFile(String objectPath) {
        validateObjectPath(objectPath);

        restClient.method(org.springframework.http.HttpMethod.DELETE)
                .uri("/storage/v1/object/{bucket}", bucket)
                .header("apikey", secretKey)
                .header("Authorization", "Bearer " + secretKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("prefixes", List.of(objectPath)))
                .retrieve()
                .toBodilessEntity();
    }

    /**
     * Проверка пути объекта.
     */
    private void validateObjectPath(String objectPath) {
        if (objectPath == null
                || objectPath.isBlank()
                || objectPath.contains("/")
                || objectPath.contains("\\")
                || objectPath.contains("..")) {

            throw new IllegalArgumentException(
                    "Некорректный путь файла в Supabase Storage"
            );
        }
    }
}