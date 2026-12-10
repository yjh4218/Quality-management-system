package com.example.ims.exception;

import com.example.ims.entity.BugReport;
import com.example.ims.service.BugReportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataAccessException;
import jakarta.persistence.PersistenceException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.NoSuchElementException;

/**
 * 전역 예외 처리기.
 * [보안] 운영 환경에서 내부 스택트레이스가 노출되지 않도록 제어하며,
 * 모든 500 에러에 대해 추적을 위한 Correlation-ID를 발급합니다.
 */
@RestControllerAdvice
@RequiredArgsConstructor
@Slf4j
public class GlobalExceptionHandler {

    private final BugReportService bugReportService;

    private boolean isEventStream(HttpServletRequest request) {
        if (request == null) return false;
        String accept = request.getHeader("Accept");
        return accept != null && accept.contains("text/event-stream");
    }

    /**
     * SSE Emitter 등 비동기 요청 타임아웃 발생 시 대응 (서블릿 무시 처리).
     */
    @ExceptionHandler(org.springframework.web.context.request.async.AsyncRequestTimeoutException.class)
    public ResponseEntity<Void> handleAsyncRequestTimeoutException(org.springframework.web.context.request.async.AsyncRequestTimeoutException ex) {
        log.debug("Async request timeout (intended for SSE connection refreshes)");
        return ResponseEntity.noContent().build();
    }

    /**
     * 클라이언트 연결 강제 종료(Broken pipe, Connection reset by peer, Response not usable) 예외 처리.
     * SSE 스트림 중 브라우저 탭 닫기/새로고침 시 발생하며, 응답 헤더가 이미 커밋되었거나 text/event-stream 상태이므로 204 No Content로 종료합니다.
     */
    @ExceptionHandler(java.io.IOException.class)
    public ResponseEntity<Void> handleIOException(java.io.IOException ex, HttpServletRequest request, HttpServletResponse response) {
        String msg = ex.getMessage();
        if ((msg != null && (msg.contains("Broken pipe") || msg.contains("Connection reset") || msg.contains("connection was aborted") || msg.contains("SocketException") || msg.contains("Response not usable") || msg.contains("response errors")))
                || (response != null && response.isCommitted())
                || isEventStream(request)) {
            log.debug("Client disconnected abruptly or stream closed ({}): {}", ex.getClass().getSimpleName(), msg);
            return ResponseEntity.noContent().build();
        }
        log.warn("IOException encountered: {}", msg);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
    }

    /**
     * SSE 스트림 중 응답 바디 작성 실패(미디어 타입 불일치 등) 예외 처리.
     */
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotWritableException.class)
    public ResponseEntity<Void> handleHttpMessageNotWritableException(org.springframework.http.converter.HttpMessageNotWritableException ex) {
        log.debug("HttpMessageNotWritableException (stream closed or incompatible media type): {}", ex.getMessage());
        return ResponseEntity.noContent().build();
    }

    /**
     * [Task 11] Bean Validation(@Valid) 실패 시 발생하는 예외 처리.
     * 필드별 상세 오류 메시지를 400 Bad Request와 함께 반환합니다.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationExceptions(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> errors = new HashMap<>();
        StringBuilder summary = new StringBuilder();
        ex.getBindingResult().getAllErrors().forEach((error) -> {
            String fieldName = (error instanceof FieldError fe) ? fe.getField() : error.getObjectName();
            String errorMessage = error.getDefaultMessage();
            errors.put(fieldName, errorMessage);
            if (summary.length() > 0) summary.append(", ");
            summary.append(errorMessage);
        });
        String msg = summary.length() > 0 ? summary.toString() : "입력값 검증에 실패하였습니다.";
        log.warn("[400 VALIDATION] {} {} - {}",
                request != null ? request.getMethod() : "",
                request != null ? request.getRequestURI() : "",
                msg);
        errors.put("message", msg);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errors);
    }

    /**
     * 요청 파라미터 타입 불일치 시 예외 처리 (400 Bad Request + WARN 로그).
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleTypeMismatchException(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String method = request != null ? request.getMethod() : "";
        String uri = request != null ? request.getRequestURI() : "";
        String requiredType = ex.getRequiredType() != null ? ex.getRequiredType().getSimpleName() : "unknown";
        log.warn("[400 BINDING] TypeMismatch on {} {} - param='{}', value='{}', expectedType='{}', reason={}",
                method, uri, ex.getName(), ex.getValue(), requiredType, ex.getMessage());
        Map<String, String> response = new HashMap<>();
        response.put("error", "TypeMismatch");
        response.put("parameter", ex.getName());
        response.put("message", String.format("요청 파라미터 '%s'의 형식이 올바르지 않습니다.", ex.getName()));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * 필수 요청 파라미터 누락 시 예외 처리 (400 Bad Request + WARN 로그).
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, String>> handleMissingParamException(MissingServletRequestParameterException ex, HttpServletRequest request) {
        String method = request != null ? request.getMethod() : "";
        String uri = request != null ? request.getRequestURI() : "";
        log.warn("[400 BINDING] MissingParam on {} {} - param='{}', type='{}'",
                method, uri, ex.getParameterName(), ex.getParameterType());
        Map<String, String> response = new HashMap<>();
        response.put("error", "MissingParameter");
        response.put("parameter", ex.getParameterName());
        response.put("message", String.format("필수 요청 파라미터 '%s'가 누락되었습니다.", ex.getParameterName()));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * 파일 업로드 용량 제한 초과 예외 처리.
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> handleMaxSizeException(MaxUploadSizeExceededException exc) {
        Map<String, String> body = new HashMap<>();
        body.put("error", "FileSizeLimitExceeded");
        body.put("message", "파일 용량이 너무 큽니다. 최대 10MB까지만 업로드 가능합니다.");
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(body);
    }

    /**
     * 잘못된 인자 전달 시 예외 처리 (400 Bad Request).
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgumentException(IllegalArgumentException ex, HttpServletRequest request) {
        log.warn("[400 ILLEGAL_ARG] {} {} - {}",
                request != null ? request.getMethod() : "",
                request != null ? request.getRequestURI() : "",
                ex.getMessage());
        Map<String, String> response = new HashMap<>();
        response.put("message", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * 리소스를 찾을 수 없을 때 예외 처리 (404 Not Found).
     */
    @ExceptionHandler(jakarta.persistence.EntityNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleEntityNotFoundException(jakarta.persistence.EntityNotFoundException ex) {
        Map<String, String> response = new HashMap<>();
        response.put("error", "EntityNotFound");
        response.put("message", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    /**
     * 정적 리소스 부재 시 예외 처리 (404 Not Found).
     * 500 Fatal Error 로그 오염을 방지합니다.
     */
    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<Map<String, String>> handleNoResourceFoundException(org.springframework.web.servlet.resource.NoResourceFoundException ex) {
        log.debug("Resource not found: {}", ex.getResourcePath());
        Map<String, String> response = new HashMap<>();
        response.put("error", "ResourceNotFound");
        response.put("message", "요청하신 리소스를 찾을 수 없습니다: " + ex.getResourcePath());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    /**
     * 지원하지 않는 HTTP 메서드 호출 시 예외 처리 (405 Method Not Allowed).
     */
    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, String>> handleMethodNotSupportedException(org.springframework.web.HttpRequestMethodNotSupportedException ex) {
        log.warn("HTTP method not supported: {} (Supported: {})", ex.getMethod(), ex.getSupportedHttpMethods());
        Map<String, String> response = new HashMap<>();
        response.put("error", "MethodNotAllowed");
        response.put("message", "지원하지 않는 HTTP 메서드 요청입니다: " + ex.getMethod());
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(response);
    }

    /**
     * 비즈니스 로직 충돌 및 정밀 상태 전이 실패 시 예외 처리 (409 Conflict).
     * SSE/비동기 스트림 중단 예외(Cannot start async 등)인 경우 204 No Content로 조용히 종료합니다.
     */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<?> handleIllegalStateException(IllegalStateException ex, HttpServletRequest request, HttpServletResponse response) {
        String msg = ex.getMessage();
        if ((msg != null && (msg.contains("Cannot start async") || msg.contains("Async request already completed")))
                || (response != null && response.isCommitted())
                || isEventStream(request)) {
            log.debug("IllegalStateException on async/stream: {}", msg);
            return ResponseEntity.noContent().build();
        }
        Map<String, String> res = new HashMap<>();
        res.put("error", "InvalidState");
        res.put("message", msg != null ? msg : "잘못된 상태입니다.");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(res);
    }

    /**
     * [추가] 낙관적 락 충돌 시 발생하는 예외 처리 (409 Conflict).
     */
    @ExceptionHandler({
        org.springframework.orm.ObjectOptimisticLockingFailureException.class,
        jakarta.persistence.OptimisticLockException.class
    })
    public ResponseEntity<Map<String, String>> handleOptimisticLockingFailureException(Exception ex) {
        log.warn("Optimistic locking failure (409): {}", ex.getMessage());
        Map<String, String> response = new HashMap<>();
        response.put("error", "OptimisticLockingFailure");
        response.put("message", "다른 사용자가 먼저 수정했습니다. 새로고침 후 다시 시도해 주세요.");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
    }

    /**
     * 권한 부족(403) 예외 처리. (이 처리가 없으면 RuntimeException으로 매핑되어 400 에러를 반환함)
     */
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleAccessDeniedException(org.springframework.security.access.AccessDeniedException ex, WebRequest request) {
        log.warn("Access denied detected: {}", ex.getMessage());
        Map<String, String> response = new HashMap<>();
        response.put("error", "AccessDenied");
        response.put("message", "해당 작업을 수행할 권한이 없습니다.");
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
    }

    /**
     * ResponseStatusException 전용 예외 처리기.
     * 컨트롤러/서비스에서 직접 던진 HTTP 상태 코드와 명확한 메시지를 마스킹 없이 전달합니다.
     */
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleResponseStatusException(org.springframework.web.server.ResponseStatusException ex) {
        log.warn("ResponseStatusException ({}): {}", ex.getStatusCode(), ex.getReason());
        Map<String, String> response = new HashMap<>();
        response.put("message", ex.getReason() != null ? ex.getReason() : ex.getMessage());
        return ResponseEntity.status(ex.getStatusCode()).body(response);
    }

    /**
     * 비즈니스 로직 및 유효성 검증 예외 처리 (400 Bad Request).
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Map<String, String>> handleBusinessException(BusinessException ex) {
        log.warn("Business Exception (400): {}", ex.getMessage());
        Map<String, String> response = new HashMap<>();
        response.put("error", "BusinessRuleViolation");
        response.put("message", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }


    /**
     * [보안/안정성 O-1] 데이터 무결성 제약조건 위반 (중복 키, 외래키 위반 등 - 409 Conflict)
     */
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleDataIntegrityViolationException(org.springframework.dao.DataIntegrityViolationException ex) {
        log.warn("Data integrity violation: {}", ex.getMessage());
        Map<String, String> response = new HashMap<>();
        response.put("error", "DataIntegrityViolation");
        response.put("message", "이미 등록된 고유 데이터(품목코드/식별번호/아이디 등)가 존재하거나 참조 무결성 제약조건에 위배됩니다.");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
    }

    /**
     * [보안/안정성 O-1] 잘못된 형식의 HTTP 요청 본문 (JSON 파싱 오류 등 - 400 Bad Request)
     */
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleHttpMessageNotReadableException(org.springframework.http.converter.HttpMessageNotReadableException ex) {
        log.warn("Malformed HTTP message body: {}", ex.getMessage());
        Map<String, String> response = new HashMap<>();
        response.put("error", "MalformedJson");
        response.put("message", "요청 데이터(JSON) 형식이 올바르지 않습니다.");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * 런타임 예외 처리.
     * 비즈니스 유효성 검사 메시지(채널 규격 오류 등)는 마스킹 없이 400 Bad Request로 반환하며,
     * NullPointer, 인덱스 초과 등 시스템 결함(버그)은 500 처리 및 버그 리포트로 자동 인계합니다.
     */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<?> handleRuntimeException(RuntimeException ex, WebRequest request) {
        String message = ex.getMessage();
        
        // NullPointerException, IndexOutOfBounds 등 프로그래밍 결함은 즉시 500 및 자동 리포트로 처리
        if (ex instanceof NullPointerException ||
            ex instanceof IndexOutOfBoundsException ||
            ex instanceof ClassCastException ||
            ex instanceof UnsupportedOperationException ||
            ex instanceof NoSuchElementException) {
            return handleGlobalException(ex, request);
        }

        // 명확한 비즈니스 안내 메시지가 있는 경우는 마스킹 우회 (400 Bad Request로 반환)
        if (message != null && (message.contains("오류]") || message.contains("규칙") || message.contains("규정") || message.contains("필수") || message.contains("초과") || message.contains("선택해 주세요") || message.contains("입력해 주세요"))) {
            log.warn("Business Runtime Exception (400): {}", message);
            Map<String, String> response = new HashMap<>();
            response.put("message", message);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }

        // Jackson, Hibernate, Spring Data / JPA 등 프레임워크·DB 내부 예외는 500 마스킹 및 Correlation-ID 추적 처리
        if (ex instanceof DataAccessException ||
            ex instanceof PersistenceException ||
            ex.getClass().getName().contains("jackson") || 
            ex.getClass().getName().contains("hibernate") ||
            (message != null && (message.contains("Interceptor") || message.contains("ByteBuddy")))) {
            return handleGlobalException(ex, request);
        }

        log.warn("Runtime exception (400): {}", message);
        Map<String, String> response = new HashMap<>();
        response.put("message", message != null ? message : "알 수 없는 오류가 발생했습니다.");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    /**
     * [Task 7] 최상위 예외 처리 (500 Internal Server Error).
     * [보안] 스택트레이스를 사용자에게 노출하지 않고 UUID/CID 기반의 Correlation-ID를 발급하여 로그 추적성을 확보하며,
     * 관리팀에 버그 리포트를 서버단에서 100% 자동 영속화합니다.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<?> handleGlobalException(Exception ex, WebRequest request) {
        String msg = ex.getMessage();
        String acceptHeader = request.getHeader("Accept");
        if ((msg != null && (msg.contains("Broken pipe") || msg.contains("Connection reset") || msg.contains("connection was aborted") || msg.contains("Response not usable")))
                || (acceptHeader != null && acceptHeader.contains("text/event-stream"))) {
            log.debug("Client disconnected abruptly in global handler: {}", msg);
            return ResponseEntity.noContent().build();
        }

        // 1. PerformanceLoggingFilter에서 주입한 Correlation-ID 확인 또는 신규 발급
        Object attrCid = (request != null) ? request.getAttribute("correlationId", WebRequest.SCOPE_REQUEST) : null;
        String correlationId = (attrCid != null) ? attrCid.toString() : ("CID-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());

        // 2. 발생 URI 및 요청자 정보 추출
        String screenName = "SERVER-EXCEPTION";
        String requestUrl = (request != null) ? request.getDescription(false) : "N/A";
        String httpMethod = "";
        if (request instanceof org.springframework.web.context.request.ServletWebRequest swr) {
            HttpServletRequest httpReq = swr.getRequest();
            if (httpReq != null) {
                httpMethod = httpReq.getMethod();
                screenName = httpMethod + " " + httpReq.getRequestURI();
                requestUrl = httpReq.getRequestURL().toString();
            }
        }

        String reporterUsername = "SYSTEM_AUTO";
        try {
            org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
                reporterUsername = auth.getName();
            }
        } catch (Exception ignored) {}

        // 3. 스택트레이스 발췌 (상위 15라인)
        StringBuilder stackBuilder = new StringBuilder();
        stackBuilder.append(ex.getClass().getName()).append(": ").append(msg).append("\n");
        StackTraceElement[] elements = ex.getStackTrace();
        if (elements != null) {
            int limit = Math.min(elements.length, 15);
            for (int i = 0; i < limit; i++) {
                stackBuilder.append("    at ").append(elements[i].toString()).append("\n");
            }
        }

        // 운영 로그에 상세 내용 기록 (Correlation-ID 연동)
        log.error("[CORRELATION-ID: {}] Unhandled server error: {}", correlationId, ex.getMessage(), ex);

        // 4. [자동 버그리포트 연동] 500 에러 발생 시 시스템 감사 및 추적을 위해 BugReport 자동 적재
        try {
            bugReportService.submitReport(BugReport.builder()
                    .screenName(screenName)
                    .errorCategory("API_500")
                    .description("[CID: " + correlationId + "] " + ex.getClass().getSimpleName() + ": " + (msg != null ? msg : "Internal Server Error"))
                    .url(requestUrl)
                    .serverError(stackBuilder.toString())
                    .steps("Unhandled server exception captured by GlobalExceptionHandler\nMethod: " + httpMethod + "\nURI: " + requestUrl + "\nCorrelation-ID: " + correlationId)
                    .severity("CRITICAL")
                    .reporterUsername(reporterUsername)
                    .build());
        } catch (Exception bugEx) {
            log.warn("Failed to auto-submit BugReport for correlation {}: {}", correlationId, bugEx.getMessage());
        }

        Map<String, Object> response = new HashMap<>();
        response.put("status", HttpStatus.INTERNAL_SERVER_ERROR.value());
        response.put("error", "InternalServerError");
        response.put("message", "서버 내부 처리 중 오류가 발생했습니다. 증상이 지속되면 관리자에게 문의하세요. (식별자: " + correlationId + ")");
        response.put("correlationId", correlationId);

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }
}
