// 全局异常处理器
package com.example.campussecondhand.exception;

import com.example.campussecondhand.common.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<?>> handleValidation(org.springframework.web.bind.MethodArgumentNotValidException e) {
        String message=e.getBindingResult().getFieldErrors().stream().findFirst()
                .map(org.springframework.validation.FieldError::getDefaultMessage).orElse("请检查填写的内容");
        return ResponseEntity.ok(ApiResponse.error(400,message));
    }

    @ExceptionHandler({org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class})
    public ResponseEntity<ApiResponse<?>> handleInvalidRequest(Exception e) {
        return ResponseEntity.ok(ApiResponse.error(400,"请求格式或参数不正确"));
    }

    @ExceptionHandler(com.example.campussecondhand.service.PasswordResetService.ResetException.class)
    public ResponseEntity<ApiResponse<?>> handlePasswordReset(
            com.example.campussecondhand.service.PasswordResetService.ResetException e) {
        return ResponseEntity.ok(ApiResponse.error(e.getCode(), e.getMessage()));
    }

    @ExceptionHandler(OrderOperationException.class)
    public ResponseEntity<ApiResponse<?>> handleOrderOperation(OrderOperationException e) {
        return ResponseEntity.ok(ApiResponse.error(e.getCode(), e.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<?>> handleException(Exception e) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error(500, "服务器内部错误"));
    }
}
