package com.dlp.platform.common.api;

import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.RateLimitException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import jakarta.validation.ConstraintViolationException;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 全局异常处理。统一将异常转换为 ErrorResponse，保证跨服务域一致的错误契约。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 平台业务/校验异常：按其 ErrorCode 的 HTTP 状态码返回。 */
    @ExceptionHandler(PlatformException.class)
    public ResponseEntity<ErrorResponse> handlePlatform(PlatformException ex) {
        ErrorCode code = ex.getErrorCode();
        String traceId = currentTraceId();
        log.warn("平台异常 [{}] {}", code.getCode(), ex.getMessage());
        if (ex instanceof RateLimitException rle) {
            ErrorResponse body = ErrorResponse.rateLimited(ex.getMessage(), traceId, rle.getRetryAfterSeconds());
            return ResponseEntity.status(code.statusCode())
                    .header(HttpHeaders.RETRY_AFTER, String.valueOf(rle.getRetryAfterSeconds()))
                    .body(body);
        }
        return ResponseEntity.status(code.statusCode()).body(ErrorResponse.of(code, ex.getMessage(), traceId));
    }

    /** 越权访问（Req 13.2）：403 + 安全审计告警由拦截层生成。 */
    @ExceptionHandler(CrossTenantAccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleCrossTenant(CrossTenantAccessDeniedException ex) {
        log.warn("越权访问拦截：{}", ex.getMessage());
        return ResponseEntity.status(ex.getErrorCode().statusCode())
                .body(ErrorResponse.of(ex.getErrorCode(), ex.getMessage(), ex.getRequestId()));
    }

    /** Bean Validation（@Valid 请求体校验失败）。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        var details = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.toList());
        log.warn("请求体校验失败：{}", details);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(ErrorCode.VALIDATION_FAILED, "请求体校验失败", currentTraceId(), details));
    }

    /** Bean Validation（路径/查询参数 @Validated 校验失败）。 */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraint(ConstraintViolationException ex) {
        var details = ex.getConstraintViolations().stream()
                .map(cv -> cv.getPropertyPath() + ": " + cv.getMessage())
                .collect(Collectors.toList());
        log.warn("参数约束校验失败：{}", details);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(ErrorCode.VALIDATION_FAILED, "参数约束校验失败", currentTraceId(), details));
    }

    /** 参数类型不匹配（如枚举/数字转换失败）。 */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        log.warn("参数类型不匹配：{}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(ErrorCode.INVALID_PARAMETER, "参数类型不匹配：" + ex.getName(), currentTraceId()));
    }

    /** 非法参数（服务层显式抛出）。 */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArg(IllegalArgumentException ex) {
        log.warn("非法参数：{}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(ErrorCode.INVALID_PARAMETER, ex.getMessage(), currentTraceId()));
    }

    /** 兜底：内部错误。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleAny(Exception ex) {
        log.error("未处理异常", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.of(ErrorCode.INTERNAL_ERROR, "内部错误", currentTraceId()));
    }

    private String currentTraceId() {
        try {
            return com.dlp.platform.common.context.TenantContextHolder.get() != null
                    ? com.dlp.platform.common.context.TenantContextHolder.get().getRequestId()
                    : UUID.randomUUID().toString();
        } catch (Exception e) {
            return UUID.randomUUID().toString();
        }
    }
}
