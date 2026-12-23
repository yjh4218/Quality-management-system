package com.example.ims.repository;

import com.example.ims.entity.RecordCancellationRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RecordCancellationRequestRepository extends JpaRepository<RecordCancellationRequest, Long> {

    List<RecordCancellationRequest> findByRecordTypeAndRecordIdOrderByIdDesc(String recordType, Long recordId);

    boolean existsByPendingKey(String pendingKey);

    boolean existsByRecordTypeAndRecordIdAndStatus(String recordType, Long recordId,
            RecordCancellationRequest.Status status);
}
