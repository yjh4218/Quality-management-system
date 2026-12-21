# 암호화 알고리즘 단계적 전환 계획 (AES-ECB 레거시 → AES-GCM)

> **원칙**: 이번 보안 패치(P1-9)에서는 기존 운영 DB 데이터를 일괄 재암호화하지 않습니다. 신규 저장은 100% `AES/GCM/NoPadding`(12바이트 랜덤 IV + 128비트 인증 태그)만 사용하며, 기존 레거시 AES-ECB 암호문은 읽기 호환 경로(`EncryptionUtil.decryptLegacy`)로만 유지합니다.

## 1. 현황
- **신규 암호화(`EncryptionUtil.encrypt`)**: `AES/GCM/NoPadding`, 매 호출마다 `SecureRandom` 12바이트 IV 생성, Base64(`[IV(12B) + CipherText + AuthTag(16B)]`) 저장.
- **키 관리**: `prod` 프로파일에서 `APP_ENCRYPTION_SECRET_KEY` 누락 또는 16자 미만 시 기동 즉시 중단(Fail-Fast). `application.properties` 내 기본 키 fallback 제거 완료.
- **레거시 호환(`EncryptionUtil.decryptLegacy`)**: 과거 AES-ECB로 저장된 컬럼(예: `system_settings` 내 `SMTP_PASSWORD` 등)을 복호화 실패 시 제한적으로 읽기 위해 유지.

## 2. 단계적 전환 로드맵 (데이터 재암호화 시)
1. **1단계 — 사전 백업 및 대상 컬럼 실사**
   - 운영 DB 스냅샷 백업 및 암호문 저장 컬럼 전수 목록화.
   - `AES-GCM` 복호화 성공 건수 vs `decryptLegacy`(ECB) 폴백 건수 집계(원문 로그 출력 금지, 건수만 확인).
2. **2단계 — 애플리케이션 쓰기 시점 점진 전환 (Lazy Re-encryption)**
   - 레거시 복호화가 성공한 행을 다음 수정/저장 시점에 `AES-GCM`으로 재저장.
   - 필요 시 관리자 1회성 배치(드라이런 모드 지원)로 잔여 레거시 행을 트랜잭션 단위(`100건` 배치)로 재암호화.
3. **3단계 — 검증**
   - 전 대상 컬럼의 `decryptLegacy` 폴백 호출 건수가 `0건`임을 최소 2주간 모니터링으로 확인.
   - 복호화 결과 정합성 샘플 검증(메일 발송 등 기능 정상 동작).
4. **4단계 — 레거시 ECB 코드 완전 제거**
   - `EncryptionUtil.decryptLegacy` 메서드 및 ECB 폴백 경로 삭제.
   - `APP_ENCRYPTION_SECRET_KEY` 로테이션 정책(연 1회 이상)과 연계해 키 버전 프리픽스(`v2:...`) 도입 검토.
