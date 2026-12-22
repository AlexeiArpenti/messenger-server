
package com.messenger.server.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        String message = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .findFirst()
                .map(error -> getValidationMessage(
                        error.getField(),
                        error.getCode()
                ))
                .orElse("Проверьте правильность введённых данных.");

        return buildError(
                HttpStatus.BAD_REQUEST,
                message,
                request
        );
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(
            ConstraintViolationException ex,
            HttpServletRequest request
    ) {
        return buildError(
                HttpStatus.BAD_REQUEST,
                "Проверьте правильность введённых данных.",
                request
        );
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiError> handleResponseStatus(
            ResponseStatusException ex,
            HttpServletRequest request
    ) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());

        String message = ex.getReason();

        if (message == null || message.isBlank()) {
            message = getDefaultMessage(status);
        }

        return buildError(status, message, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleOtherExceptions(
            Exception ex,
            HttpServletRequest request
    ) {
        ex.printStackTrace();

        return buildError(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Произошла внутренняя ошибка сервера. Попробуйте позже.",
                request
        );
    }

    private ResponseEntity<ApiError> buildError(
            HttpStatus status,
            String message,
            HttpServletRequest request
    ) {
        ApiError error = new ApiError(
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI()
        );

        return ResponseEntity.status(status).body(error);
    }

    private String getValidationMessage(String field, String code) {

        if ("username".equals(field)) {
            if ("Size".equals(code)) {
                return "Имя пользователя должно содержать от 3 до 50 символов.";
            }
            return "Введите имя пользователя.";
        }

        if ("email".equals(field)) {
            if ("Email".equals(code)) {
                return "Введите корректный адрес электронной почты.";
            }
            return "Введите адрес электронной почты.";
        }

        if ("password".equals(field)) {
            if ("Size".equals(code)) {
                return "Пароль должен содержать от 8 до 100 символов.";
            }
            return "Введите пароль.";
        }

        return "Проверьте правильность введённых данных.";
    }

    private String getDefaultMessage(HttpStatus status) {
        return switch (status) {
            case UNAUTHORIZED ->
                    "Не удалось выполнить вход. Проверьте имя пользователя и пароль.";
            case FORBIDDEN ->
                    "У вас недостаточно прав для выполнения этого действия.";
            case NOT_FOUND ->
                    "Запрашиваемый объект не найден.";
            case CONFLICT ->
                    "Возник конфликт данных. Проверьте введённую информацию.";
            default ->
                    "Произошла ошибка. Попробуйте ещё раз.";
        };
    }
}
