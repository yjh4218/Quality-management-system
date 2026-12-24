package com.example.ims.repository;

import com.example.ims.entity.MailRecipientApproval;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MailRecipientApprovalRepository extends JpaRepository<MailRecipientApproval, Long> {
    List<MailRecipientApproval> findByEmail(String email);
}
