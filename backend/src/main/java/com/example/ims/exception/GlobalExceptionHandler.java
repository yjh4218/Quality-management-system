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
 * [기능 정의] 애플리케이션 전역에서 발생하는 예외를 일관된 HTTP 응답으로 변환하는 중앙 예외 처리기.
 * [주요 역할]
 * - 검증 실패, 타입 불일치, 권한 부족(403), 리소스 부재(404), 낙관적 락/무결성 충돌(409), 비즈니스 예외(400) 등을 상태 코드별로 처리합니다.
 * - SSE(text/event-stream) 연결 끊김 및 비동기 타임아웃 예외를 204 No Content로 조용히 종료합니다.
 * - 미처리 500 서버 오류 발생 시 Correlation-ID를 발급하고 {@link BugReportService}를 통해 자동 버그 리포트를 적재합니다.
 * [트랜잭션/보안/성능 정책]
 * - 운영 환경에서 내부 스택트레이스 및 DB/프레임워크 상세 예외가 클라이언트에 노출되지 않도록 마스킹합니다.
 * - 모든 500 오류에 UUID 기반 Correlation-ID를 부여하여 서버 로그와 고객 문의를 추적할 수 있습니다.
 * [연관 컴포넌트] {@link BusinessException}, {@link BugReportService}, {@link BugReport}
 */
@RestControllerAdvice
@RequiredArgsConstructor
@Slf4j
public class GlobalExceptionHandler {

    private final BugReportService bugReportService;

    /**
     * 요청의 Accept 헤더를 확인하여 SSE(Server-Sent Events) 스트림 요청인지 판별합니다.
     *
     * @param request 현재 HTTP 서블릿 요청
     * @return {@code text/event-stream} 포함 시 true, 그 외 false
     */
    private boolean isEventStream(HttpServletRequest request) {
        if (request == null) return false;
        String accept = request.getHeader("Accept");
        return accept != null && accept.contains("text/event-stream");
    }

    /**
     * SSE Emitter 등 비동기 요청 타임아웃 발생 시 대응합니다.
     *
     * @param ex 비동기 요청 타임아웃 예외
     * @return 204 No Content 응답
     */
    @ExceptionHandler(org.springframework.web.context.request.async.AsyncRequestTimeoutException.class)
    public ResponseEntity<Void> handleAsyncRequestTimeoutException(org.springframework.web.context.request.async.AsyncRequestTimeoutException ex) {
        log.debug("Async request timeout (intended for SSE connection refreshes)");
        return ResponseEntity.noContent().build();
    }

    /**
     * 클라이언트 연결 강제 종료(Broken pipe, Connection reset by peer 등)로 인한 IOException을 처리합니다.
     * 응답이 이미 커밋되었거나 SSE 스트림인 경우 204 No Content로 종료하며, 그 외에는 500 응답을 반환합니다.
     *
     * @param ex 발생한 IOException
     * @param request 현재 HTTP 요청
     * @param response 현재 HTTP 응답
     * @return 204 No Content 또는 500 Internal Server Error 응답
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
     * SSE 스트림 중 응답 바디 작성 실패(미디어 타입 불일치 등) 예외를 처리합니다.
     *
     * @param ex HttpMessageNotWritableException
     * @return 204 No Content 응답
     */
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotWritableException.class)
    public ResponseEntity<Void> handleHttpMessageNotWritableException(org.springframework.http.converter.HttpMessageNotWritableException ex) {
        log.debug("HttpMessageNotWritableException (stream closed or incompatible media type): {}", ex.getMessage());
        return ResponseEntity.noContent().build();
    }

    /**
     * Bean Validation(@Valid) 실패 시 필드별 상세 오류 메시지를 400 Bad Request와 함께 반환합니다.
     *
     * @param ex MethodArgumentNotValidException
     * @param request 현재 HTTP 요청
     * @return 필드별 오류 맵 및 요약 메시지가 포함된 400 응답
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
     * 요청 파라미터 타입 불일치 시 400 Bad Request 응답과 WARN 로그를 기록합니다.
     *
     * @param ex MethodArgumentTypeMismatchException
     * @param request 현재 HTTP 요청
     * @return 오류 코드, 파라미터명, 안내 메시지가 포함된 400 응답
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
     * 필수 요청 파라미터 누락 시 400 Bad Request 응답과 WARN 로그를 기록합니다.
     *
     * @param ex MissingServletRequestParameterException
     * @param request 현재 HTTP 요청
     * @return 오류 코드, 파라미터명, 안내 메시지가 포함된 400 응답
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
     * 파일 업로드 용량 제한 초과 시 413 Payload Too Large 응답을 반환합니다.
     *
     * @param exc MaxUploadSizeExceededException
     * @return 최대 업로드 용량 안내가 포함된 413 응답
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> handleMaxSizeException(MaxUploadSizeExceededException exc) {
        Map<String, String> body = new HashMap<>();
        body.put("error", "FileSizeLimitExceeded");
        body.put("message", "파일 용량이 너무 큽니다. 최대 10MB까지만 업로드 가능합니다.");
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(body);
    }

    /**
     * 잘못된 인자 전달 시 400 Bad Request 응답을 반환합니다.
     *
     * @param ex IllegalArgumentException
     * @param request 현재 HTTP 요청
     * @return 예외 메시지가 포함된 400 응답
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
     * JPA 엔티티를 찾을 수 없을 때 404 Not Found 응답을 반환합니다.
     *
     * @param ex EntityNotFoundException
     * @return EntityNotFound 오류 응답
     */
    @ExceptionHandler(jakarta.persistence.EntityNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleEntityNotFoundException(jakarta.persistence.EntityNotFoundException ex) {
        Map<String, String> response = new HashMap<>();
        response.put("error", "EntityNotFound");
        response.put("message", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    /**
     * 정적 리소스 부재 시 404 Not Found 응답을 반환하여 500 Fatal 로그 오염을 방지합니다.
     *
     * @param ex NoResourceFoundException
     * @return ResourceNotFound 오류 응답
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
     * 지원하지 않는 HTTP 메서드 호출 시 405 Method Not Allowed 응답을 반환합니다.
     *
     * @param ex HttpRequestMethodNotSupportedException
     * @return MethodNotAllowed 오류 응답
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
     * 비즈니스 로직 충돌 및 상태 전이 실패 시 409 Conflict를 반환하며, 비동기/SSE 스트림 중단 시에는 204 No Content로 종료합니다.
     *
     * @param ex IllegalStateException
     * @param request 현재 HTTP 요청
     * @param response 현재 HTTP 응답
     * @return 204 No Content 또는 409 Conflict 응답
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
     * 낙관적 락 충돌 발생 시 409 Conflict 응답을 반환합니다.
     *
     * @param ex ObjectOptimisticLockingFailureException 또는 OptimisticLockException
     * @return OptimisticLockingFailure 오류 응답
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
     * Spring Security 권한 부족(403 Forbidden) 예외를 처리합니다.
     *
     * @param ex AccessDeniedException
     * @param request 현재 웹 요청
     * @return AccessDenied 오류 응답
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
     * 컨트롤러/서비스에서 명시적으로 던진 ResponseStatusException의 상태 코드와 사유를 그대로 반환합니다.
     *
     * @param ex ResponseStatusException
     * @return 지정된 HTTP 상태 코드 및 사유 메시지 응답
     */
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleResponseStatusException(org.springframework.web.server.ResponseStatusException ex) {
        log.warn("ResponseStatusException ({}): {}", ex.getStatusCode(), ex.getReason());
        Map<String, String> response = new HashMap<>();
        response.put("message", ex.getReason() != null ? ex.getReason() : ex.getMessage());
        return ResponseEntity.status(ex.getStatusCode()).body(response);
    }

    /** 메일 수신자 확인: 미등록 주소는 409, 다른 제조사 주소는 400. 로그에는 주소를 남기지 않는다. */
    @ExceptionHandler(RecipientException.class)
    public ResponseEntity<Map<String, Object>> handleRecipientException(RecipientException ex) {
        log.warn("Mail recipient check: rejected={}, count={}", ex.isRejected(), ex.getEmails().size());
        Map<String, Object> response = new HashMap<>();
        response.put("success", false);
        response.put("code", ex.isRejected() ? "RECIPIENT_REJECTED" : "UNREGISTERED_RECIPIENTS");
        response.put("message", ex.isRejected() ? ex.getMessage() + " (" + String.join(", ", ex.getEmails()) + ")" : ex.getMessage());
        response.put("emails", ex.getEmails());
        return ResponseEntity.status(ex.isRejected() ? HttpStatus.BAD_REQUEST : HttpStatus.CONFLICT).body(response);
    }

    /**
     * 도메인 비즈니스 규칙 위반({@link BusinessException}) 시 400 Bad Request 응답을 반환합니다.
     *
     * @param ex BusinessException
     * @return BusinessRuleViolation 오류 응답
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
     * 데이터 무결성 제약조건 위반(중복 키, 외래키 위반 등) 시 409 Conflict 응답을 반환합니다.
     *
     * @param ex DataIntegrityViolationException
     * @return DataIntegrityViolation 오류 응답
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
     * 잘못된 형식의 HTTP 요청 본문(JSON 파싱 오류 등) 시 400 Bad Request 응답을 반환합니다.
     *
     * @param ex HttpMessageNotReadableException
     * @return MalformedJson 오류 응답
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
     * 일반 런타임 예외를 성격에 따라 400 Bad Request 또는 500 글로벌 핸들러로 분기 처리합니다.
     *
     * @param ex RuntimeException
     * @param request 현재 웹 요청
     * @return 400 Bad Request 또는 {@link #handleGlobalException(Exception, WebRequest)} 위임 결과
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

    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, String>> handleMediaType(org.springframework.web.HttpMediaTypeNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(Map.of("error", "Unsupported Media Type", "message", "지원하지 않는 Content-Type 입니다."));
    }

    /**
     * 미처리 최상위 예외를 500 Internal Server Error로 처리하고 Correlation-ID 발급 및 자동 버그 리포트를 적재합니다.
     *
     * @param ex 처리되지 않은 예외
     * @param request 현재 웹 요청
     * @return Correlation-ID가 포함된 500 응답(또는 SSE 연결 끊김 시 204 No Content)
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
