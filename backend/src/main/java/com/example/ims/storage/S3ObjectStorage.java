package com.example.ims.storage;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.InputStream;

/** AWS S3 및 S3 호환 저장소 구현. */
public class S3ObjectStorage implements ObjectStorage {

    private final S3Client client;
    private final String bucket;

    public S3ObjectStorage(S3Client client, String bucket) {
        this.client = client;
        this.bucket = bucket;
    }

    @Override
    public void put(String key, byte[] data, String contentType, String contentDisposition) {
        client.putObject(r -> r.bucket(bucket).key(key).contentType(contentType).contentDisposition(contentDisposition),
                RequestBody.fromBytes(data));
    }

    @Override
    public boolean exists(String key) {
        try {
            client.headObject(r -> r.bucket(bucket).key(key));
            return true;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) return false;
            throw e;
        }
    }

    @Override
    public InputStream open(String key) {
        return client.getObject(r -> r.bucket(bucket).key(key));
    }

    @Override
    public void delete(String key) {
        client.deleteObject(r -> r.bucket(bucket).key(key));
    }
}
