package com.example.ims.storage;

import java.io.IOException;
import java.io.InputStream;

/**
 * 원격 객체 저장소. 키는 업로드 루트 기준 상대 경로다.
 * 로컬 디스크 캐시와 DB 백업은 {@code FileStorageService}가 담당한다.
 */
public interface ObjectStorage {

    void put(String key, byte[] data, String contentType, String contentDisposition) throws IOException;

    boolean exists(String key);

    InputStream open(String key) throws IOException;

    void delete(String key);
}
