package com.example.ims.config;

import com.example.ims.storage.ObjectStorage;
import com.example.ims.storage.S3ObjectStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;

import java.net.URI;

/**
 * [기능 정의] 첨부파일 저장소 타입(`local` 또는 `s3`)에 따라 원격 저장소 빈을 구성하는 설정 클래스입니다.
 *
 * [주요 역할]
 * - `storage.type`이 `s3`인 경우에만 자격 증명(액세스 키 또는 IAM 역할)과 엔드포인트/리전 설정으로 원격 저장소를 생성합니다.
 * - 커스텀 S3 호환 스토리지(`storage.s3.endpoint`) 및 표준 AWS 리전(`storage.s3.region`)을 모두 지원합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - `local` 모드에서는 `null`을 반환하여 불필요한 AWS SDK 클라이언트 초기화 및 연결 시도를 방지합니다.
 *
 * [연관 컴포넌트]
 * - 파일 업로드/서빙 서비스 및 `FileServingController`
 */
@Configuration
public class StorageConfig {

    @Value("${storage.s3.endpoint:}")
    private String endpoint;

    @Value("${storage.s3.region:ap-northeast-2}")
    private String region;

    @Value("${storage.s3.access-key:}")
    private String accessKey;

    @Value("${storage.s3.secret-key:}")
    private String secretKey;

    @Value("${storage.type:local}")
    private String storageType;

    @Value("${storage.s3.bucket:}")
    private String bucket;

    /**
     * `storage.type`이 `"s3"`일 때 S3/S3 호환 저장소를 생성하고, 로컬 모드에서는 `null`을 반환합니다.
     *
     * @return 원격 저장소 (로컬 모드인 경우 `null`)
     */
    @Bean
    public ObjectStorage objectStorage() {
        // 1. 로컬 스토리지 모드일 때는 S3 클라이언트를 생성하지 않음
        if (!"s3".equalsIgnoreCase(storageType)) {
            return null; // Local mode
        }

        // 2. 액세스 키가 없으면 SDK 기본 자격 증명(EC2/ECS의 IAM 역할 등)을 사용한다
        S3ClientBuilder builder = S3Client.builder().region(Region.of(region));
        if (accessKey != null && !accessKey.isBlank()) {
            builder.credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)));
        }

        // 3. 커스텀 S3 호환 엔드포인트(Supabase/MinIO 등): 경로 방식 주소를 쓰고, 호환 저장소가 지원하지 않는 기본 체크섬은 끈다
        if (endpoint != null && !endpoint.isEmpty()) {
            builder.endpointOverride(URI.create(endpoint))
                    .forcePathStyle(true)
                    .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                    .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                    .serviceConfiguration(S3Configuration.builder().chunkedEncodingEnabled(false).build());
        }

        return new S3ObjectStorage(builder.build(), bucket);
    }
}
