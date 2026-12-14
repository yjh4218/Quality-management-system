/**
 * @fileoverview 신제품 생산감리 5대 사진·체크리스트·계측 카테고리 상수 정의
 * @description 용기·단상자·인박스·아웃박스·팔레트별 필수 촬영 항목, 조건부 플래그(`hasInboxOrZipperBag`, `hasChannelSticker`, `hasCornerPost`) 및 계측 필드를 정의합니다.
 * @api 없음 (정적 상수 모듈)
 * @related ../ProductionAuditPage.jsx
 */
/** 신제품 생산감리 5대 점검 카테고리 정의 목록 */
export const PRODUCTION_AUDIT_CATEGORIES = [
    {
        code: 'CONTAINER',
        number: 1,
        title: '1. 용기 사진',
        field: 'containerImages',
        description: '용기 순중량 측정값 및 충진·착인·외관 사진 (3~5장 권장)',
        checklist: ['충진 완료 상태', '착인 이미지', '정면', '측면', '후면'],
        measurementField: {
            key: 'containerNetWeight',
            label: '용기 순중량 측정값 (g)',
            placeholder: '예: 102.5',
            unit: 'g'
        }
    },
    {
        code: 'UNIT_BOX',
        number: 2,
        title: '2. 단상자 사진',
        field: 'boxImages',
        description: '단상자 6면 외관 및 포장 후 무게 측정 사진 (총 6장 권장)',
        checklist: ['정면', '후면', '측면', '상단', '하단', '단상자 포장 후 무게 측정']
    },
    {
        code: 'INBOX',
        number: 3,
        title: '3. 인박스(지퍼백) 포장 사진',
        field: 'inboxImages',
        conditionalFlag: 'hasInboxOrZipperBag',
        description: '인박스/지퍼백 적용 품목 전용 촬영 항목',
        checklist: ['현품표 부착', '제품 입수', '무게 측정']
    },
    {
        code: 'OUTBOX',
        number: 4,
        title: '4. 아웃박스 포장 사진',
        field: 'outboxImages',
        description: '아웃박스 현품표·입수·무게 및 채널 스티커(해당 시) 촬영',
        checklist: ['현품표 부착', '제품 입수', '무게 측정'],
        conditionalChecklistItem: {
            flag: 'hasChannelSticker',
            label: '채널 스티커 부착 (포장사양서 적용 대상)'
        }
    },
    {
        code: 'PALLET',
        number: 5,
        title: '5. 팔레트 포장 사진',
        field: 'palletImages',
        description: '팔레트 현품표·바코드·적재·각대(해당 시)·무게 및 총 높이 기록',
        checklist: ['팔레트 현품표 부착', '바코드 라벨 부착', '팔레트 적재', '팔레트 무게 측정'],
        conditionalChecklistItem: {
            flag: 'hasCornerPost',
            label: '각대 적용 (포장사양서 적용 대상)'
        },
        measurementField: {
            key: 'palletTotalHeightMm',
            label: '팔레트 포함 총 높이 (mm)',
            placeholder: '예: 1350',
            unit: 'mm'
        }
    }
];
