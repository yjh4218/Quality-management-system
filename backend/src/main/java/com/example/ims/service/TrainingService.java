package com.example.ims.service;

import com.example.ims.dto.*;
import com.example.ims.entity.*;
import com.example.ims.event.EntityChangeEvent;
import com.example.ims.repository.TrainingCourseRepository;
import com.example.ims.repository.TrainingRecordRepository;
import com.example.ims.repository.UserQualificationRepository;
import com.example.ims.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

/**
 * 교육훈련 및 직무 자격(Training &amp; Competence) 관리 서비스
 *
 * <p><b>[기능 정의]</b><br>
 * ISO 13485:2016 §6.2, ISO 22716 §3 및 화장품법 제3조·제7조 준수를 위해
 * 표준 교육과정 마스터, 교육이수·평가 기록, 직무 자격 부여 및 대시보드 KPI를 관리합니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>표준 교육과정({@link TrainingCourse}) 검색, 등록(코드 중복 검증), 수정 및 논리 삭제</li>
 *   <li>교육이수 기록({@link TrainingRecord}) 등록·수정 시 교육주기 기반 만료일 자동 산출 및 합격 기준 점수 자동 판정</li>
 *   <li>직무 자격({@link UserQualification}) 부여, 갱신 및 논리 삭제</li>
 *   <li>교육 이수율, 30일 내 만료 예정/만료 건수 등 대시보드 KPI 집계({@link #getMetrics})</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>조회 메서드는 {@code @Transactional(readOnly = true)}, 변경 메서드는 {@code @Transactional}을 적용합니다.</li>
 *   <li>모든 삭제는 논리 삭제(Soft Delete)로 처리하며 변경 시 {@link EntityChangeEvent}를 발행합니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link TrainingCourseRepository}, {@link TrainingRecordRepository}, {@link UserQualificationRepository},
 * {@link UserRepository}, {@link ApplicationEventPublisher}
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TrainingService {

    private final TrainingCourseRepository courseRepository;
    private final TrainingRecordRepository recordRepository;
    private final UserQualificationRepository qualificationRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    // =========================================================================
    // 1. 표준 교육과정 마스터 (Training Course)
    // =========================================================================

    /**
     * 카테고리, 대상 제품군, 상태 및 키워드 조건으로 표준 교육과정 목록을 조회합니다.
     *
     * @param category     교육 카테고리 필터 (선택)
     * @param targetFamily 대상 제품군 필터 (선택)
     * @param status       상태 필터 (선택)
     * @param keyword      검색 키워드 (선택)
     * @return 교육과정 목록
     */
    @Transactional(readOnly = true)
    public List<TrainingCourse> getCourses(TrainingCategory category, ProductFamily targetFamily, String status, String keyword) {
        if (category == null && targetFamily == null && (status == null || status.isBlank()) && (keyword == null || keyword.isBlank())) {
            return courseRepository.findByIsDeletedFalseOrderByCreatedAtDesc();
        }
        return courseRepository.searchCourses(category, targetFamily, (status != null && !status.isBlank()) ? status : null, (keyword != null && !keyword.isBlank()) ? keyword : null);
    }

    /**
     * ID로 단일 교육과정을 조회합니다.
     *
     * @param id 교육과정 ID
     * @return 교육과정 엔티티
     * @throws IllegalArgumentException 존재하지 않거나 삭제된 교육과정인 경우
     */
    @Transactional(readOnly = true)
    public TrainingCourse getCourseById(Long id) {
        return courseRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않거나 삭제된 교육과정입니다. ID: " + id));
    }

    /**
     * 신규 표준 교육과정을 등록합니다. 교육과정 코드 중복 여부를 검증합니다.
     *
     * @param request  교육과정 등록 요청 DTO
     * @param username 등록자 사용자명
     * @return 저장된 교육과정 엔티티
     * @throws IllegalArgumentException 교육과정 코드가 이미 존재하는 경우
     */
    @Transactional
    public TrainingCourse createCourse(TrainingCourseRequest request, String username) {
        if (courseRepository.existsByCourseCodeAndIsDeletedFalse(request.getCourseCode())) {
            throw new IllegalArgumentException("이미 사용 중인 교육과정 코드입니다: " + request.getCourseCode());
        }

        TrainingCourse course = TrainingCourse.builder()
                .courseCode(request.getCourseCode().trim())
                .courseName(request.getCourseName().trim())
                .category(request.getCategory())
                .targetFamily(request.getTargetFamily() != null ? request.getTargetFamily() : ProductFamily.COMMON)
                .targetAudience(request.getTargetAudience())
                .cycleMonths(request.getCycleMonths() != null ? request.getCycleMonths() : 12)
                .passingScore(request.getPassingScore() != null ? request.getPassingScore() : 70)
                .trainingHours(request.getTrainingHours() != null ? request.getTrainingHours() : 2.0)
                .isRequired(request.getIsRequired() != null ? request.getIsRequired() : true)
                .instructor(request.getInstructor())
                .description(request.getDescription())
                .materialUrl(request.getMaterialUrl())
                .status(request.getStatus() != null && !request.getStatus().isBlank() ? request.getStatus() : "ACTIVE")
                .createdBy(username)
                .updatedBy(username)
                .build();

        TrainingCourse saved = courseRepository.save(course);

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("TRAINING_COURSE")
                .entityId(saved.getId())
                .action("CREATE")
                .modifier(username)
                .modifierUsername(username)
                .description("신규 교육과정 등록: " + saved.getCourseCode() + " (" + saved.getCourseName() + ")")
                .newEntity(saved)
                .build());

        log.info(">>>> [TRAINING] Created course: {} by {}", saved.getCourseCode(), username);
        return saved;
    }

    /**
     * 기존 표준 교육과정 정보를 수정합니다.
     *
     * @param id       교육과정 ID
     * @param request  수정 요청 DTO
     * @param username 수정자 사용자명
     * @return 수정된 교육과정 엔티티
     * @throws IllegalArgumentException 변경하려는 교육과정 코드가 중복된 경우
     */
    @Transactional
    public TrainingCourse updateCourse(Long id, TrainingCourseRequest request, String username) {
        TrainingCourse course = getCourseById(id);

        if (!course.getCourseCode().equals(request.getCourseCode().trim())) {
            if (courseRepository.existsByCourseCodeAndIsDeletedFalse(request.getCourseCode().trim())) {
                throw new IllegalArgumentException("이미 사용 중인 교육과정 코드입니다: " + request.getCourseCode());
            }
            course.setCourseCode(request.getCourseCode().trim());
        }

        course.setCourseName(request.getCourseName().trim());
        course.setCategory(request.getCategory());
        course.setTargetFamily(request.getTargetFamily() != null ? request.getTargetFamily() : ProductFamily.COMMON);
        course.setTargetAudience(request.getTargetAudience());
        course.setCycleMonths(request.getCycleMonths() != null ? request.getCycleMonths() : 12);
        course.setPassingScore(request.getPassingScore() != null ? request.getPassingScore() : 70);
        course.setTrainingHours(request.getTrainingHours() != null ? request.getTrainingHours() : 2.0);
        course.setIsRequired(request.getIsRequired() != null ? request.getIsRequired() : true);
        course.setInstructor(request.getInstructor());
        course.setDescription(request.getDescription());
        course.setMaterialUrl(request.getMaterialUrl());
        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            course.setStatus(request.getStatus());
        }
        course.setUpdatedBy(username);

        TrainingCourse saved = courseRepository.save(course);

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("TRAINING_COURSE")
                .entityId(saved.getId())
                .action("UPDATE")
                .modifier(username)
                .modifierUsername(username)
                .description("교육과정 수정: " + saved.getCourseCode())
                .newEntity(saved)
                .build());

        log.info(">>>> [TRAINING] Updated course: {} by {}", saved.getCourseCode(), username);
        return saved;
    }

    /**
     * 교육과정을 논리 삭제(Soft Delete) 처리합니다.
     *
     * @param id       교육과정 ID
     * @param username 삭제 요청자 사용자명
     */
    @Transactional
    public void deleteCourse(Long id, String username) {
        TrainingCourse course = getCourseById(id);
        course.setIsDeleted(true);
        course.setDeletedAt(LocalDateTime.now());
        course.setUpdatedBy(username);
        courseRepository.save(course);

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("TRAINING_COURSE")
                .entityId(course.getId())
                .action("DELETE")
                .modifier(username)
                .modifierUsername(username)
                .description("교육과정 삭제: " + course.getCourseCode())
                .build());

        log.info(">>>> [TRAINING] Deleted course: {} by {}", course.getCourseCode(), username);
    }

    // =========================================================================
    // 2. 교육이수 및 평가 기록 (Training Record)
    // =========================================================================

    /**
     * 과정, 카테고리, 이수 상태, 유효성 평가, 부서 및 키워드 조건으로 교육이수 기록을 조회합니다.
     *
     * @param courseId         교육과정 ID 필터 (선택)
     * @param category         교육 카테고리 필터 (선택)
     * @param completionStatus 이수 상태 필터 (선택)
     * @param effectiveness    유효성 평가 상태 필터 (선택)
     * @param department       부서 필터 (선택)
     * @param keyword          검색 키워드 (선택)
     * @return 교육이수 기록 목록
     */
    @Transactional(readOnly = true)
    public List<TrainingRecord> getRecords(Long courseId, TrainingCategory category, TrainingCompletionStatus completionStatus, EffectivenessEvaluation effectiveness, String department, String keyword) {
        if (courseId == null && category == null && completionStatus == null && effectiveness == null && (department == null || department.isBlank()) && (keyword == null || keyword.isBlank())) {
            return recordRepository.findByIsDeletedFalseOrderByTrainingDateDesc();
        }
        return recordRepository.searchRecords(courseId, category, completionStatus, effectiveness, (department != null && !department.isBlank()) ? department : null, (keyword != null && !keyword.isBlank()) ? keyword : null);
    }

    /**
     * ID로 단일 교육이수 기록을 조회합니다.
     *
     * @param id 교육이수 기록 ID
     * @return 교육이수 기록 엔티티
     * @throws IllegalArgumentException 존재하지 않거나 삭제된 기록인 경우
     */
    @Transactional(readOnly = true)
    public TrainingRecord getRecordById(Long id) {
        return recordRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않거나 삭제된 교육이수 기록입니다. ID: " + id));
    }

    /**
     * 신규 교육이수 기록을 등록합니다. 과정의 교육주기와 합격 기준 점수를 반영하여 만료일 및 합격 여부를 자동 산출합니다.
     *
     * @param request  교육이수 기록 요청 DTO
     * @param username 등록자 사용자명
     * @return 저장된 교육이수 기록 엔티티
     */
    @Transactional
    public TrainingRecord createRecord(TrainingRecordRequest request, String username) {
        TrainingCourse course = getCourseById(request.getCourseId());

        // 번호 자동 생성 (예: TRR-202610-001)
        String recordNo = request.getRecordNo();
        if (recordNo == null || recordNo.trim().isEmpty()) {
            recordNo = generateRecordNo();
        }

        // 유효 만료일 자동 계산: trainingDate + course.cycleMonths
        LocalDate trainingDate = request.getTrainingDate() != null ? request.getTrainingDate() : LocalDate.now();
        LocalDate expiryDate = request.getExpiryDate();
        if (expiryDate == null) {
            int months = (course.getCycleMonths() != null && course.getCycleMonths() > 0) ? course.getCycleMonths() : 12;
            expiryDate = trainingDate.plusMonths(months);
        }

        // 합격 및 이수상태 자동 판정
        Integer score = request.getScore();
        boolean isPassed = false;
        TrainingCompletionStatus status = request.getCompletionStatus();
        if (score != null) {
            isPassed = score >= (course.getPassingScore() != null ? course.getPassingScore() : 70);
            if (status == null) {
                status = isPassed ? TrainingCompletionStatus.COMPLETED : TrainingCompletionStatus.FAILED;
            }
        } else if (status == null) {
            status = TrainingCompletionStatus.SCHEDULED;
        }

        // 대상자 부서/직책 보완
        String department = request.getDepartment();
        String position = request.getPosition();
        if (department == null || department.isBlank() || position == null || position.isBlank()) {
            Optional<User> uOpt = userRepository.findByUsername(request.getUsername());
            if (uOpt.isPresent()) {
                if (department == null || department.isBlank()) department = uOpt.get().getDepartment();
                if (position == null || position.isBlank()) position = uOpt.get().getPosition();
            }
        }

        TrainingRecord record = TrainingRecord.builder()
                .recordNo(recordNo)
                .courseId(course.getId())
                .courseCode(course.getCourseCode())
                .courseName(course.getCourseName())
                .category(course.getCategory())
                .targetFamily(course.getTargetFamily())
                .userId(request.getUserId())
                .username(request.getUsername().trim())
                .traineeName(request.getTraineeName().trim())
                .department(department)
                .position(position)
                .trainingDate(trainingDate)
                .expiryDate(expiryDate)
                .completionStatus(status)
                .score(score)
                .isPassed(isPassed)
                .evaluationMethod(request.getEvaluationMethod() != null ? request.getEvaluationMethod() : EvaluationMethod.WRITTEN_TEST)
                .effectivenessEvaluation(request.getEffectivenessEvaluation() != null ? request.getEffectivenessEvaluation() : EffectivenessEvaluation.PENDING)
                .effectivenessEvaluator(request.getEffectivenessEvaluator())
                .effectivenessDate(request.getEffectivenessDate())
                .effectivenessNotes(request.getEffectivenessNotes())
                .certificateUrl(request.getCertificateUrl())
                .certificateFileName(request.getCertificateFileName())
                .certificateFileSize(request.getCertificateFileSize())
                .remarks(request.getRemarks())
                .createdBy(username)
                .updatedBy(username)
                .build();

        TrainingRecord saved = recordRepository.save(record);

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("TRAINING_RECORD")
                .entityId(saved.getId())
                .action("CREATE")
                .modifier(username)
                .modifierUsername(username)
                .description("교육이수 기록 등록: " + saved.getRecordNo() + " (" + saved.getTraineeName() + " - " + saved.getCourseName() + ")")
                .newEntity(saved)
                .build());

        log.info(">>>> [TRAINING] Created record: {} for user: {} by {}", saved.getRecordNo(), saved.getUsername(), username);
        return saved;
    }

    /**
     * 기존 교육이수 기록의 일자, 점수, 유효성 평가 및 수료증 정보를 갱신합니다.
     *
     * @param id       교육이수 기록 ID
     * @param request  수정 요청 DTO
     * @param username 수정자 사용자명
     * @return 수정된 교육이수 기록 엔티티
     */
    @Transactional
    public TrainingRecord updateRecord(Long id, TrainingRecordRequest request, String username) {
        TrainingRecord record = getRecordById(id);
        TrainingCourse course = getCourseById(record.getCourseId());

        if (request.getTrainingDate() != null) {
            record.setTrainingDate(request.getTrainingDate());
            if (request.getExpiryDate() != null) {
                record.setExpiryDate(request.getExpiryDate());
            } else {
                int months = (course.getCycleMonths() != null && course.getCycleMonths() > 0) ? course.getCycleMonths() : 12;
                record.setExpiryDate(request.getTrainingDate().plusMonths(months));
            }
        } else if (request.getExpiryDate() != null) {
            record.setExpiryDate(request.getExpiryDate());
        }

        if (request.getScore() != null) {
            record.setScore(request.getScore());
            boolean isPassed = request.getScore() >= (course.getPassingScore() != null ? course.getPassingScore() : 70);
            record.setIsPassed(isPassed);
            if (request.getCompletionStatus() != null) {
                record.setCompletionStatus(request.getCompletionStatus());
            } else {
                record.setCompletionStatus(isPassed ? TrainingCompletionStatus.COMPLETED : TrainingCompletionStatus.FAILED);
            }
        } else if (request.getCompletionStatus() != null) {
            record.setCompletionStatus(request.getCompletionStatus());
        }

        if (request.getEvaluationMethod() != null) record.setEvaluationMethod(request.getEvaluationMethod());
        if (request.getEffectivenessEvaluation() != null) record.setEffectivenessEvaluation(request.getEffectivenessEvaluation());
        if (request.getEffectivenessEvaluator() != null) record.setEffectivenessEvaluator(request.getEffectivenessEvaluator());
        if (request.getEffectivenessDate() != null) record.setEffectivenessDate(request.getEffectivenessDate());
        if (request.getEffectivenessNotes() != null) record.setEffectivenessNotes(request.getEffectivenessNotes());
        if (request.getCertificateUrl() != null) record.setCertificateUrl(request.getCertificateUrl());
        if (request.getCertificateFileName() != null) record.setCertificateFileName(request.getCertificateFileName());
        if (request.getCertificateFileSize() != null) record.setCertificateFileSize(request.getCertificateFileSize());
        if (request.getRemarks() != null) record.setRemarks(request.getRemarks());
        record.setUpdatedBy(username);

        TrainingRecord saved = recordRepository.save(record);

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("TRAINING_RECORD")
                .entityId(saved.getId())
                .action("UPDATE")
                .modifier(username)
                .modifierUsername(username)
                .description("교육이수 기록 갱신: " + saved.getRecordNo())
                .newEntity(saved)
                .build());

        log.info(">>>> [TRAINING] Updated record: {} by {}", saved.getRecordNo(), username);
        return saved;
    }

    /**
     * 교육이수 기록을 논리 삭제(Soft Delete) 처리합니다.
     *
     * @param id       교육이수 기록 ID
     * @param username 삭제 요청자 사용자명
     */
    @Transactional
    public void deleteRecord(Long id, String username) {
        TrainingRecord record = getRecordById(id);
        record.setIsDeleted(true);
        record.setDeletedAt(LocalDateTime.now());
        record.setUpdatedBy(username);
        recordRepository.save(record);

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("TRAINING_RECORD")
                .entityId(record.getId())
                .action("DELETE")
                .modifier(username)
                .modifierUsername(username)
                .description("교육이수 기록 삭제: " + record.getRecordNo())
                .build());

        log.info(">>>> [TRAINING] Deleted record: {} by {}", record.getRecordNo(), username);
    }

    // =========================================================================
    // 3. 직무 자격 관리 (User Qualification - Competence Matrix)
    // =========================================================================

    /**
     * 자격 유형, 상태, 부서 및 키워드 조건으로 직무 자격 목록을 조회합니다.
     *
     * @param type       자격 유형 필터 (선택)
     * @param status     자격 상태 필터 (선택)
     * @param department 부서 필터 (선택)
     * @param keyword    검색 키워드 (선택)
     * @return 직무 자격 목록
     */
    @Transactional(readOnly = true)
    public List<UserQualification> getQualifications(QualificationType type, QualificationStatus status, String department, String keyword) {
        if (type == null && status == null && (department == null || department.isBlank()) && (keyword == null || keyword.isBlank())) {
            return qualificationRepository.findByIsDeletedFalseOrderByCertifiedDateDesc();
        }
        return qualificationRepository.searchQualifications(type, status, (department != null && !department.isBlank()) ? department : null, (keyword != null && !keyword.isBlank()) ? keyword : null);
    }

    /**
     * ID로 단일 직무 자격 항목을 조회합니다.
     *
     * @param id 직무 자격 ID
     * @return 직무 자격 엔티티
     * @throws IllegalArgumentException 존재하지 않거나 삭제된 항목인 경우
     */
    @Transactional(readOnly = true)
    public UserQualification getQualificationById(Long id) {
        return qualificationRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않거나 삭제된 직무 자격 항목입니다. ID: " + id));
    }

    /**
     * 사용자에게 신규 직무 자격을 부여합니다. 사용자 마스터에서 부서/직책을 보완하고 만료일 미지정 시 1년 후로 설정합니다.
     *
     * @param request  직무 자격 부여 요청 DTO
     * @param username 부여자 사용자명
     * @return 저장된 직무 자격 엔티티
     */
    @Transactional
    public UserQualification createQualification(UserQualificationRequest request, String username) {
        String department = request.getDepartment();
        String position = request.getPosition();
        if (department == null || department.isBlank() || position == null || position.isBlank()) {
            Optional<User> uOpt = userRepository.findByUsername(request.getUsername());
            if (uOpt.isPresent()) {
                if (department == null || department.isBlank()) department = uOpt.get().getDepartment();
                if (position == null || position.isBlank()) position = uOpt.get().getPosition();
            }
        }

        LocalDate certifiedDate = request.getCertifiedDate() != null ? request.getCertifiedDate() : LocalDate.now();
        LocalDate expiryDate = request.getExpiryDate() != null ? request.getExpiryDate() : certifiedDate.plusYears(1);

        UserQualification qualification = UserQualification.builder()
                .userId(request.getUserId())
                .username(request.getUsername().trim())
                .employeeName(request.getEmployeeName().trim())
                .department(department)
                .position(position)
                .qualificationName(request.getQualificationName().trim())
                .qualificationType(request.getQualificationType())
                .qualificationStatus(request.getQualificationStatus() != null ? request.getQualificationStatus() : QualificationStatus.QUALIFIED)
                .certifiedDate(certifiedDate)
                .expiryDate(expiryDate)
                .requiredCourseCode(request.getRequiredCourseCode())
                .certificateNumber(request.getCertificateNumber())
                .authorizerName(request.getAuthorizerName())
                .remarks(request.getRemarks())
                .createdBy(username)
                .updatedBy(username)
                .build();

        UserQualification saved = qualificationRepository.save(qualification);

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("USER_QUALIFICATION")
                .entityId(saved.getId())
                .action("CREATE")
                .modifier(username)
                .modifierUsername(username)
                .description("직무 자격 부여: " + saved.getEmployeeName() + " - " + saved.getQualificationName())
                .newEntity(saved)
                .build());

        log.info(">>>> [TRAINING] Granted qualification: {} to {} by {}", saved.getQualificationName(), saved.getUsername(), username);
        return saved;
    }

    /**
     * 기존 직무 자격의 상태, 유효기간 및 인증 정보를 갱신합니다.
     *
     * @param id       직무 자격 ID
     * @param request  수정 요청 DTO
     * @param username 수정자 사용자명
     * @return 수정된 직무 자격 엔티티
     */
    @Transactional
    public UserQualification updateQualification(Long id, UserQualificationRequest request, String username) {
        UserQualification q = getQualificationById(id);

        q.setQualificationName(request.getQualificationName().trim());
        q.setQualificationType(request.getQualificationType());
        if (request.getEmployeeName() != null && !request.getEmployeeName().isBlank()) {
            q.setEmployeeName(request.getEmployeeName().trim());
        }
        if (request.getQualificationStatus() != null) q.setQualificationStatus(request.getQualificationStatus());
        if (request.getCertifiedDate() != null) q.setCertifiedDate(request.getCertifiedDate());
        if (request.getExpiryDate() != null) q.setExpiryDate(request.getExpiryDate());
        if (request.getRequiredCourseCode() != null) q.setRequiredCourseCode(request.getRequiredCourseCode());
        if (request.getCertificateNumber() != null) q.setCertificateNumber(request.getCertificateNumber());
        if (request.getAuthorizerName() != null) q.setAuthorizerName(request.getAuthorizerName());
        if (request.getRemarks() != null) q.setRemarks(request.getRemarks());
        q.setUpdatedBy(username);

        UserQualification saved = qualificationRepository.save(q);

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("USER_QUALIFICATION")
                .entityId(saved.getId())
                .action("UPDATE")
                .modifier(username)
                .modifierUsername(username)
                .description("직무 자격 갱신: " + saved.getEmployeeName() + " - " + saved.getQualificationName())
                .newEntity(saved)
                .build());

        log.info(">>>> [TRAINING] Updated qualification: {} by {}", saved.getId(), username);
        return saved;
    }

    /**
     * 직무 자격 항목을 논리 삭제(Soft Delete) 처리합니다.
     *
     * @param id       직무 자격 ID
     * @param username 삭제 요청자 사용자명
     */
    @Transactional
    public void deleteQualification(Long id, String username) {
        UserQualification q = getQualificationById(id);
        q.setIsDeleted(true);
        q.setDeletedAt(LocalDateTime.now());
        q.setUpdatedBy(username);
        qualificationRepository.save(q);

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("USER_QUALIFICATION")
                .entityId(q.getId())
                .action("DELETE")
                .modifier(username)
                .modifierUsername(username)
                .description("직무 자격 삭제: " + q.getQualificationName() + " (" + q.getEmployeeName() + ")")
                .build());

        log.info(">>>> [TRAINING] Deleted qualification: {} by {}", q.getId(), username);
    }

    // =========================================================================
    // 4. 대시보드 KPI 서머리 통계
    // =========================================================================

    /**
     * 교육과정, 이수율, 만료 예정(30일 이내)/만료 건수 및 자격 보유 현황 KPI 지표를 집계합니다.
     *
     * @return 교육훈련 KPI 메트릭 응답 DTO
     */
    @Transactional(readOnly = true)
    public TrainingMetricsResponse getMetrics() {
        LocalDate today = LocalDate.now();
        LocalDate in30Days = today.plusDays(30);

        long totalCourses = courseRepository.countByIsDeletedFalse();
        long activeCourses = courseRepository.countByIsDeletedFalseAndStatus("ACTIVE");
        long requiredCourses = courseRepository.countByIsDeletedFalseAndIsRequiredTrue();

        long totalRecords = recordRepository.countByIsDeletedFalse();
        long completedRecords = recordRepository.countByIsDeletedFalseAndCompletionStatus(TrainingCompletionStatus.COMPLETED);
        long scheduledRecords = recordRepository.countByIsDeletedFalseAndCompletionStatus(TrainingCompletionStatus.SCHEDULED)
                + recordRepository.countByIsDeletedFalseAndCompletionStatus(TrainingCompletionStatus.IN_PROGRESS);

        double completionRate = totalRecords > 0 ? Math.round((double) completedRecords / totalRecords * 1000.0) / 10.0 : 0.0;
        long expiringSoonRecords = recordRepository.countExpiringSoon(today, in30Days);
        long expiredRecords = recordRepository.countExpired(today);

        long totalQualifications = qualificationRepository.countByIsDeletedFalse();
        long qualifiedUsers = qualificationRepository.countByIsDeletedFalseAndQualificationStatus(QualificationStatus.QUALIFIED);
        long expiringSoonQualifications = qualificationRepository.countExpiringSoon(today, in30Days);

        return TrainingMetricsResponse.builder()
                .totalCourses(totalCourses)
                .activeCourses(activeCourses)
                .requiredCourses(requiredCourses)
                .totalRecords(totalRecords)
                .completedRecords(completedRecords)
                .completionRate(completionRate)
                .scheduledRecords(scheduledRecords)
                .expiringSoonRecords(expiringSoonRecords)
                .expiredRecords(expiredRecords)
                .totalQualifications(totalQualifications)
                .qualifiedUsers(qualifiedUsers)
                .expiringSoonQualifications(expiringSoonQualifications)
                .build();
    }

    private String generateRecordNo() {
        String ym = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMM"));
        long next = com.example.ims.util.DocumentNumbers.nextSequence(recordRepository.findUsedRecordNos("TRR-"), "TRR-\\d{6}-(\\d{1,12})");
        return String.format("TRR-%s-%03d", ym, next);
    }
}
