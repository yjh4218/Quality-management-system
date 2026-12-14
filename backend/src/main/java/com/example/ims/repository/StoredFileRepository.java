package com.example.ims.repository;

import com.example.ims.entity.StoredFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * [기능 정의] DB/로컬/S3 파일 메타데이터 및 바이너리 저장소({@link StoredFile}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link StoredFile} (`stored_files`)
 * [주요 조회 패턴] 파일 경로(`filePath`) 단건 조회, 전체 파일 경로 목록 및 총 저장 용량 집계
 */
@Repository
public interface StoredFileRepository extends JpaRepository<StoredFile, String> {

    Optional<StoredFile> findByFilePath(String filePath);

    @Query("SELECT s.filePath FROM StoredFile s")
    java.util.List<String> findAllFilePaths();

    @Query("SELECT COALESCE(SUM(s.fileSize), 0) FROM StoredFile s")
    Long getTotalStorageSize();
}
