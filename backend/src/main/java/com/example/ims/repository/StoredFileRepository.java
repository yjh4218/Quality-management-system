package com.example.ims.repository;

import com.example.ims.entity.StoredFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * [기능 정의] DB/로컬/S3 파일 메타데이터 및 바이너리 저장소({@link StoredFile}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link StoredFile} (`stored_files`)
 * [주요 조회 정책] 파일 경로(`filePath`) 단건 조회, 전체 파일 경로 목록 및 총 저장 용량(`fileSize`) 합계 집계
 */
@Repository
public interface StoredFileRepository extends JpaRepository<StoredFile, String> {

    /**
     * 저장 파일 경로(`filePath`)로 파일 메타데이터 및 저장 정보를 단건 조회합니다.
     *
     * @param filePath 저장 파일 경로
     * @return 저장 파일 엔티티(Optional)
     */
    Optional<StoredFile> findByFilePath(String filePath);

    /**
     * 저장소에 등록된 모든 파일의 경로 문자열 목록을 조회합니다.
     *
     * @return 전체 파일 경로 목록
     */
    @Query("SELECT s.filePath FROM StoredFile s")
    java.util.List<String> findAllFilePaths();

    /**
     * 저장소에 보관된 전체 파일의 총 용량(바이트 단위)을 합산하여 조회합니다.
     *
     * @return 총 저장 용량(데이터가 없으면 0 반환)
     */
    @Query("SELECT COALESCE(SUM(s.fileSize), 0) FROM StoredFile s")
    Long getTotalStorageSize();

    /** 파일 본문을 읽지 않고 소유 제조사 ID만 조회합니다. */
    @Query("SELECT s.manufacturerId FROM StoredFile s WHERE s.filePath = :path")
    Long findOwnerId(@org.springframework.data.repository.query.Param("path") String path);

    /** 파일 본문을 읽지 않고 저장된 이름만 조회합니다. */
    @Query("SELECT s.fileName FROM StoredFile s WHERE s.filePath = :path")
    String findFileName(@org.springframework.data.repository.query.Param("path") String path);

    /** 해당 제조사 소유 파일의 원래 이름(본문 제외). 소유가 아니거나 없으면 null. */
    @Query("SELECT s.fileName FROM StoredFile s WHERE s.filePath = :path AND s.manufacturerId = :ownerId")
    String findOwnedFileName(@org.springframework.data.repository.query.Param("path") String path,
                             @org.springframework.data.repository.query.Param("ownerId") Long ownerId);

    /** 소유 제조사가 없는 파일 경로 목록(본문 제외). */
    @Query("SELECT s.filePath FROM StoredFile s WHERE s.manufacturerId IS NULL")
    java.util.List<String> findUnownedPaths();

    /** 소유자가 비어 있을 때만 채웁니다. */
    @org.springframework.data.jpa.repository.Modifying
    @Query("UPDATE StoredFile s SET s.manufacturerId = :ownerId WHERE s.filePath = :path AND s.manufacturerId IS NULL")
    int assignOwnerIfMissing(@org.springframework.data.repository.query.Param("path") String path,
                             @org.springframework.data.repository.query.Param("ownerId") Long ownerId);
}
