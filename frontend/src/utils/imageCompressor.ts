/**
 * @fileoverview 브라우저 Canvas API 기반 이미지 WebP 자동 압축 및 병렬 업로드 동시성 제어 유틸리티
 * @description 고해상도 이미지를 최대 1600px 해상도 및 WebP(0.82, 미지원 시 JPEG 폴백)로 압축하여
 * 네트워크 전송량과 스토리지 비용을 절감하고, 다중 파일 비동기 작업의 동시 실행 수를 제한합니다.
 * @related imageOptimizer.js
 */

/** 이미지 최대 가로/세로 리사이징 한계(px) */
export const MAX_IMAGE_DIMENSION = 1600;
/** 기본 압축 품질 (0.0 ~ 1.0) */
export const IMAGE_QUALITY = 0.82;
/** 기본 최대 동시 업로드/작업 수 */
export const MAX_CONCURRENT_UPLOADS = 3;

/**
 * 이미지 파일을 지정된 최대 해상도와 품질의 WebP(미지원 시 JPEG)로 리사이징·압축합니다.
 *
 * @description 비이미지 파일, 100KB 이하 소형 파일, SVG, GIF 애니메이션은 원본을 그대로 반환하며,
 * 압축 결과가 원본보다 큰 경우에도 안전하게 원본 파일을 반환합니다.
 * @param {File} file - 원본 파일 객체
 * @param {number} [maxWidth=MAX_IMAGE_DIMENSION] - 최대 허용 너비(px)
 * @param {number} [maxHeight=MAX_IMAGE_DIMENSION] - 최대 허용 높이(px)
 * @param {number} [quality=IMAGE_QUALITY] - 압축 품질 (0~1)
 * @returns {Promise<File>} 압축된 `File` 객체 또는 조건 미충족 시 원본 `File`
 */
export const compressImageToWebP = async (
    file: File, 
    maxWidth: number = MAX_IMAGE_DIMENSION, 
    maxHeight: number = MAX_IMAGE_DIMENSION, 
    quality: number = IMAGE_QUALITY
): Promise<File> => {
    // 1. 이미지가 아니거나 이미 100KB 이하의 소형 파일인 경우 원본 유지
    if (!file || !file.type || !file.type.startsWith('image/')) {
        return file;
    }
    if (file.size <= 100 * 1024) {
        return file;
    }
    // SVG나 GIF 애니메이션은 원본 유지
    if (file.type === 'image/svg+xml' || file.type === 'image/gif') {
        return file;
    }

    return new Promise<File>((resolve) => {
        try {
            const reader = new FileReader();
            reader.readAsDataURL(file);
            reader.onload = (event) => {
                const img = new Image();
                img.src = event.target.result as string;
                img.onload = () => {
                    let width = img.width;
                    let height = img.height;

                    // 비율 유지하며 최대 해상도 제한 (MAX_IMAGE_DIMENSION)
                    if (width > maxWidth || height > maxHeight) {
                        if (width > height) {
                            height = Math.round((height * maxWidth) / width);
                            width = maxWidth;
                        } else {
                            width = Math.round((width * maxHeight) / height);
                            height = maxHeight;
                        }
                    }

                    const canvas = document.createElement('canvas');
                    canvas.width = width;
                    canvas.height = height;
                    const ctx = canvas.getContext('2d');
                    ctx.imageSmoothingEnabled = true;
                    ctx.imageSmoothingQuality = 'high';
                    ctx.drawImage(img, 0, 0, width, height);

                    // WebP 압축 시도 (미지원 브라우저는 JPEG로 fallback)
                    canvas.toBlob(
                        (blob) => {
                            if (!blob) {
                                // WebP toBlob 실패 시 JPEG fallback
                                canvas.toBlob(
                                    (fallbackBlob) => {
                                        if (!fallbackBlob || fallbackBlob.size >= file.size) {
                                            resolve(file);
                                            return;
                                        }
                                        const origName = file.name || 'image.jpg';
                                        const baseName = origName.substring(0, origName.lastIndexOf('.')) || origName;
                                        resolve(new File([fallbackBlob], `${baseName}.jpg`, {
                                            type: 'image/jpeg',
                                            lastModified: Date.now()
                                        }));
                                    },
                                    'image/jpeg',
                                    quality
                                );
                                return;
                            }

                            const origName = file.name || 'image.webp';
                            const baseName = origName.substring(0, origName.lastIndexOf('.')) || origName;
                            const newFileName = `${baseName}.webp`;

                            const compressedFile = new File([blob], newFileName, {
                                type: 'image/webp',
                                lastModified: Date.now()
                            });

                            // 압축 후 파일이 원본보다 작은 경우에만 압축본 채택 (안전 fallback)
                            if (compressedFile.size < file.size) {
                                resolve(compressedFile);
                            } else {
                                resolve(file);
                            }
                        },
                        'image/webp',
                        quality
                    );
                };
                img.onerror = () => resolve(file); // 이미지 로드 실패 시 원본 반환
            };
            reader.onerror = () => resolve(file);
        } catch (e) {
            console.warn('[ImageOptimizer] Fallback to original file:', e);
            resolve(file);
        }
    });
};

/**
 * `compressImageToWebP`의 별칭(Alias) 함수입니다.
 */
export const optimizeImage = compressImageToWebP;

/**
 * 최대 `limit`개의 비동기 작업을 워커 풀로 병렬 실행하는 동시성 제어 유틸리티입니다.
 *
 * @param {Array} items - 처리할 아이템 배열
 * @param {Function} fn - 각 아이템을 처리할 비동기 함수 `(item, index) => Promise<any>`
 * @param {number} [limit=MAX_CONCURRENT_UPLOADS] - 최대 동시 실행 개수 (기본 3)
 * @param {Function|null} [onProgress=null] - 진행률 콜백 `(completedCount, totalCount) => void`
 * @returns {Promise<Array>} 입력 순서와 동일한 결과 배열 (개별 실패 시 `{ error }` 객체 저장)
 */
export const runWithConcurrency = async (
    items: any[], 
    fn: (item: any, index: number) => Promise<any>, 
    limit: number = MAX_CONCURRENT_UPLOADS, 
    onProgress: ((done: number, total: number) => void) | null = null
): Promise<any[]> => {
    if (!items || items.length === 0) return [];
    const results = new Array(items.length);
    let currentIndex = 0;
    let completedCount = 0;

    const workerCount = Math.min(limit, items.length);
    const workers = Array.from({ length: workerCount }, async () => {
        while (currentIndex < items.length) {
            const index = currentIndex++;
            try {
                results[index] = await fn(items[index], index);
            } catch (err) {
                results[index] = { error: err };
            } finally {
                completedCount++;
                if (typeof onProgress === 'function') {
                    onProgress(completedCount, items.length);
                }
            }
        }
    });

    await Promise.all(workers);
    return results;
};
