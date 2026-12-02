export const INSPECTION_LEVEL_META = {
    TIGHTENED: {
        key: 'TIGHTENED',
        label: '🔴 집중 점검',
        shortLabel: '집중 점검 대상',
        bg: '#fef2f2',
        color: '#dc2626',
        border: '#fca5a5'
    },
    NORMAL: {
        key: 'NORMAL',
        label: '🟡 일반',
        shortLabel: '일반 점검',
        bg: '#fefce8',
        color: '#ca8a04',
        border: '#fde047'
    },
    REDUCED: {
        key: 'REDUCED',
        label: '🟢 간소화',
        shortLabel: '간소화 점검',
        bg: '#f0fdf4',
        color: '#16a34a',
        border: '#86efac'
    }
};

export const getInspectionLevelMeta = (level) => {
    if (!level) return INSPECTION_LEVEL_META.NORMAL;
    return INSPECTION_LEVEL_META[String(level).toUpperCase()] || INSPECTION_LEVEL_META.NORMAL;
};
