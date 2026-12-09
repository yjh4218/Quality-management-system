package com.example.ims.service;

import java.util.List;

public interface EmailSender {
    record EmailBatchItem(String to, String subject, String body) {}

    void send(String to, String subject, String body) throws Exception;

    default void sendBatch(List<EmailBatchItem> items) throws Exception {
        if (items == null || items.isEmpty()) return;
        for (EmailBatchItem item : items) {
            if (item != null) {
                send(item.to(), item.subject(), item.body());
            }
        }
    }

    boolean isConfigured();
}
