import React from 'react';

/**
 * @fileoverview 폼 임시저장 복원 안내 배너 컴포넌트
 * @description 작성 중이던 임시 저장본(`hasDraft`)이 존재할 때 상단에 안내 배너를 표시하여 원클릭 복원 또는 삭제를 지원합니다.
 *              Tailwind CSS 미사용 (`index.css`의 `.draft-restore-*` 클래스 전용).
 * @api 없음
 * @related StandardWorkspaceDrawer
 * @param {Object} props
 * @param {boolean} props.hasDraft - 임시 저장본 존재 여부 (`false`이면 미렌더링)
 * @param {string} [props.draftSavedAt] - 자동 저장 시각 표시 문자열
 * @param {Function} [props.onRestore] - 복원 버튼 클릭 콜백
 * @param {Function} [props.onClear] - 삭제 버튼 클릭 콜백
 * @returns {JSX.Element|null} 임시저장 복원 배너 또는 null
 */
const DraftRestoreBanner = ({
    hasDraft,
    draftSavedAt,
    onRestore,
    onClear
}) => {
    // 임시 저장본이 없으면 배너를 렌더링하지 않음
    if (!hasDraft) return null;

    return (
        <div className="draft-restore-banner">
            <div className="draft-restore-content">
                <span>💾 작성 중이던 임시 저장본이 있습니다.</span>
                {draftSavedAt && (
                    <span className="draft-restore-time">({draftSavedAt} 자동 저장)</span>
                )}
            </div>
            <div className="draft-restore-actions">
                <button
                    type="button"
                    className="draft-restore-btn restore"
                    onClick={onRestore}
                >
                    🔄 복원하기
                </button>
                <button
                    type="button"
                    className="draft-restore-btn dismiss"
                    onClick={onClear}
                >
                    삭제
                </button>
            </div>
        </div>
    );
};

export default DraftRestoreBanner;
