package com.example.ims.config;

import com.amazonaws.auth.AWSStaticCredentialsProvider;
import com.amazonaws.auth.BasicAWSCredentials;
import com.amazonaws.client.builder.AwsClientBuilder;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.AmazonS3ClientBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * [기능 정의] 첨부파일 저장소 타입(`local` 또는 `s3`)에 따라 `AmazonS3` 클라이언트 빈을 구성하는 설정 클래스입니다.
 *
 * [주요 역할]
 * - `storage.type`이 `s3`인 경우에만 자격 증명(`accessKey`, `secretKey`)과 엔드포인트/리전 설정으로 `AmazonS3` 클라이언트를 생성합니다.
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

    /**
     * `storage.type`이 `"s3"`일 때 S3/S3 호환 스토리지 클라이언트를 생성하고, 로컬 모드에서는 `null`을 반환합니다.
     *
     * @return 설정된 `AmazonS3` 클라이언트 (로컬 모드인 경우 `null`)
     */
    @Bean
    public AmazonS3 amazonS3() {
        // 1. 로컬 스토리지 모드일 때는 S3 클라이언트를 생성하지 않음
        if (!"s3".equalsIgnoreCase(storageType)) {
            return null; // Local mode
        }

        // 2. S3 자격 증명 기반 빌더 초기화
        AmazonS3ClientBuilder builder = AmazonS3ClientBuilder.standard()
                .withCredentials(new AWSStaticCredentialsProvider(new BasicAWSCredentials(accessKey, secretKey)));

        // 3. 커스텀 S3 호환 엔드포인트(Supabase/MinIO 등) 또는 표준 AWS 리전 분기 설정
        if (endpoint != null && !endpoint.isEmpty()) {
            builder.withEndpointConfiguration(new AwsClientBuilder.EndpointConfiguration(endpoint, region));
        } else {
            builder.withRegion(region);
        }

        return builder.build();
    }
}
