package com.example.ims.controller;

import com.example.ims.dto.TrainingCourseRequest;
import com.example.ims.dto.TrainingMetricsResponse;
import com.example.ims.dto.TrainingRecordRequest;
import com.example.ims.dto.UserQualificationRequest;
import com.example.ims.entity.*;
import com.example.ims.service.TrainingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * 🎓 교육훈련 및 자격관리 (Training & Competence) REST 컨트롤러.
 * ISO 13485:2016 §6.2, ISO 22716 §3 및 화장품법 제3조·제7조 준수.
 */
/**
 * [기능 정의] 품질·규제 교육과정 마스터, 개인별 교육 이수 및 직무 자격 인증 현황을 관리합니다.
 * [주요 역할] 과정 개설, 이수 기록·평가 점수 등록, 효과성 검증, 직무-작업자 자격 매트릭스 조회
 * [접근 권한/격리 정책] @perm.can('trainingManagement', ...) 기반 통제
 * [연관 서비스/화면] TrainingService / TrainingManagementPage.jsx
 */
@Tag(name = "04-교육훈련 및 자격관리", description = "ISO 13485 §6.2 / ISO 22716 §3 기반 교육과정, 이수평가, 효과성 검증 및 직무자격 매트릭스 API")
@RestController
@RequestMapping("/api/training")
@RequiredArgsConstructor
public class TrainingController {

    private final TrainingService service;

    // =========================================================================
    // 1. 교육과정 마스터 (Courses)
    // =========================================================================

    /**
     * 교육훈련 및 자격관리 목록/상세 조회 (getCourses)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 목록/상세 조회 (getCourses)", description = "교육훈련 및 자격관리 GET 엔드포인트(/courses) - 권한: @perm.can('trainingManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/courses")
    @PreAuthorize("@perm.can('trainingManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<TrainingCourse>> getCourses(
            @RequestParam(required = false) TrainingCategory category,
            @RequestParam(required = false) ProductFamily targetFamily,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        return ResponseEntity.ok(service.getCourses(category, targetFamily, status, keyword));
    }

    /**
     * 교육훈련 및 자격관리 목록/상세 조회 (getCourseById)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 목록/상세 조회 (getCourseById)", description = "교육훈련 및 자격관리 GET 엔드포인트(/courses/{id}) - 권한: @perm.can('trainingManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/courses/{id}")
    @PreAuthorize("@perm.can('trainingManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<TrainingCourse> getCourseById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getCourseById(id));
    }

    /**
     * 교육훈련 및 자격관리 신규 등록/제출 (createCourse)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'CREATE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 신규 등록/제출 (createCourse)", description = "교육훈련 및 자격관리 POST 엔드포인트(/courses) - 권한: @perm.can('trainingManagement', 'CREATE') and !@perm.isManufacturer()")
    @PostMapping("/courses")
    @PreAuthorize("@perm.can('trainingManagement', 'CREATE') and !@perm.isManufacturer()")
    public ResponseEntity<TrainingCourse> createCourse(
            @Valid @RequestBody TrainingCourseRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createCourse(request, username));
    }

    /**
     * 교육훈련 및 자격관리 수정/상태 전이 (updateCourse)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'EDIT') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 수정/상태 전이 (updateCourse)", description = "교육훈련 및 자격관리 PUT 엔드포인트(/courses/{id}) - 권한: @perm.can('trainingManagement', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/courses/{id}")
    @PreAuthorize("@perm.can('trainingManagement', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<TrainingCourse> updateCourse(
            @PathVariable Long id,
            @Valid @RequestBody TrainingCourseRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateCourse(id, request, username));
    }

    /**
     * 교육훈련 및 자격관리 삭제/복구 (deleteCourse)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'DELETE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 삭제/복구 (deleteCourse)", description = "교육훈련 및 자격관리 DELETE 엔드포인트(/courses/{id}) - 권한: @perm.can('trainingManagement', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/courses/{id}")
    @PreAuthorize("@perm.can('trainingManagement', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteCourse(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteCourse(id, username);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // 2. 교육이수 및 평가 기록 (Records)
    // =========================================================================

    /**
     * 교육훈련 및 자격관리 목록/상세 조회 (getRecords)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 목록/상세 조회 (getRecords)", description = "교육훈련 및 자격관리 GET 엔드포인트(/records) - 권한: @perm.can('trainingManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/records")
    @PreAuthorize("@perm.can('trainingManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<TrainingRecord>> getRecords(
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) TrainingCategory category,
            @RequestParam(required = false) TrainingCompletionStatus completionStatus,
            @RequestParam(required = false) EffectivenessEvaluation effectiveness,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String keyword) {
        return ResponseEntity.ok(service.getRecords(courseId, category, completionStatus, effectiveness, department, keyword));
    }

    /**
     * 교육훈련 및 자격관리 목록/상세 조회 (getRecordById)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 목록/상세 조회 (getRecordById)", description = "교육훈련 및 자격관리 GET 엔드포인트(/records/{id}) - 권한: @perm.can('trainingManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/records/{id}")
    @PreAuthorize("@perm.can('trainingManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<TrainingRecord> getRecordById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getRecordById(id));
    }

    /**
     * 교육훈련 및 자격관리 신규 등록/제출 (createRecord)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'CREATE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 신규 등록/제출 (createRecord)", description = "교육훈련 및 자격관리 POST 엔드포인트(/records) - 권한: @perm.can('trainingManagement', 'CREATE') and !@perm.isManufacturer()")
    @PostMapping("/records")
    @PreAuthorize("@perm.can('trainingManagement', 'CREATE') and !@perm.isManufacturer()")
    public ResponseEntity<TrainingRecord> createRecord(
            @Valid @RequestBody TrainingRecordRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createRecord(request, username));
    }

    /**
     * 교육훈련 및 자격관리 수정/상태 전이 (updateRecord)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'EDIT') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 수정/상태 전이 (updateRecord)", description = "교육훈련 및 자격관리 PUT 엔드포인트(/records/{id}) - 권한: @perm.can('trainingManagement', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/records/{id}")
    @PreAuthorize("@perm.can('trainingManagement', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<TrainingRecord> updateRecord(
            @PathVariable Long id,
            @Valid @RequestBody TrainingRecordRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateRecord(id, request, username));
    }

    /**
     * 교육훈련 및 자격관리 삭제/복구 (deleteRecord)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'DELETE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 삭제/복구 (deleteRecord)", description = "교육훈련 및 자격관리 DELETE 엔드포인트(/records/{id}) - 권한: @perm.can('trainingManagement', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/records/{id}")
    @PreAuthorize("@perm.can('trainingManagement', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteRecord(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteRecord(id, username);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // 3. 직무 자격 관리 (Qualifications)
    // =========================================================================

    /**
     * 교육훈련 및 자격관리 목록/상세 조회 (getQualifications)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 목록/상세 조회 (getQualifications)", description = "교육훈련 및 자격관리 GET 엔드포인트(/qualifications) - 권한: @perm.can('trainingManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/qualifications")
    @PreAuthorize("@perm.can('trainingManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<UserQualification>> getQualifications(
            @RequestParam(required = false) QualificationType type,
            @RequestParam(required = false) QualificationStatus status,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String keyword) {
        return ResponseEntity.ok(service.getQualifications(type, status, department, keyword));
    }

    /**
     * 교육훈련 및 자격관리 목록/상세 조회 (getQualificationById)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 목록/상세 조회 (getQualificationById)", description = "교육훈련 및 자격관리 GET 엔드포인트(/qualifications/{id}) - 권한: @perm.can('trainingManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/qualifications/{id}")
    @PreAuthorize("@perm.can('trainingManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<UserQualification> getQualificationById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getQualificationById(id));
    }

    /**
     * 교육훈련 및 자격관리 신규 등록/제출 (createQualification)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'CREATE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 신규 등록/제출 (createQualification)", description = "교육훈련 및 자격관리 POST 엔드포인트(/qualifications) - 권한: @perm.can('trainingManagement', 'CREATE') and !@perm.isManufacturer()")
    @PostMapping("/qualifications")
    @PreAuthorize("@perm.can('trainingManagement', 'CREATE') and !@perm.isManufacturer()")
    public ResponseEntity<UserQualification> createQualification(
            @Valid @RequestBody UserQualificationRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createQualification(request, username));
    }

    /**
     * 교육훈련 및 자격관리 수정/상태 전이 (updateQualification)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'EDIT') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 수정/상태 전이 (updateQualification)", description = "교육훈련 및 자격관리 PUT 엔드포인트(/qualifications/{id}) - 권한: @perm.can('trainingManagement', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/qualifications/{id}")
    @PreAuthorize("@perm.can('trainingManagement', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<UserQualification> updateQualification(
            @PathVariable Long id,
            @Valid @RequestBody UserQualificationRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateQualification(id, request, username));
    }

    /**
     * 교육훈련 및 자격관리 삭제/복구 (deleteQualification)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'DELETE') or hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 삭제/복구 (deleteQualification)", description = "교육훈련 및 자격관리 DELETE 엔드포인트(/qualifications/{id}) - 권한: @perm.can('trainingManagement', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/qualifications/{id}")
    @PreAuthorize("@perm.can('trainingManagement', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteQualification(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteQualification(id, username);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // 4. 대시보드 KPI 서머리 지표
    // =========================================================================

    /**
     * 교육훈련 및 자격관리 목록/상세 조회 (getMetrics)
     * - 주요 처리 흐름: 교육훈련 및 자격관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trainingManagement', 'VIEW') or hasAnyRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "교육훈련 및 자격관리 목록/상세 조회 (getMetrics)", description = "교육훈련 및 자격관리 GET 엔드포인트(/metrics) - 권한: @perm.can('trainingManagement', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/metrics")
    @PreAuthorize("@perm.can('trainingManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<TrainingMetricsResponse> getMetrics() {
        return ResponseEntity.ok(service.getMetrics());
    }
}
