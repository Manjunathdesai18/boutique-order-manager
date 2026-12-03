package com.boutique.manager.repository;

import com.boutique.manager.model.NotificationMessage;
import com.boutique.manager.model.NotificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationMessageRepository extends JpaRepository<NotificationMessage, Long> {

    Page<NotificationMessage> findAllByOrderByCreatedAtDesc(Pageable pageable);

    List<NotificationMessage> findTop20ByStatusOrderByCreatedAtAsc(NotificationStatus status);
}
