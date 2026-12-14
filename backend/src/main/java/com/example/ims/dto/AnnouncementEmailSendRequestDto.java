package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * [기능 정의] 공지사항 이메일 발송 요청 DTO
 * [사용 위치] AnnouncementController (/api/announcements/{id}/send-email) 및 공지사항 관리 화면
 * [주의사항] recipientEmails 목록이 비어 있으면 발송 대상 없음으로 처리됨
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnnouncementEmailSendRequestDto {
    /** 수신자 이메일 주소 목록 */
    private List<String> recipientEmails;
}
