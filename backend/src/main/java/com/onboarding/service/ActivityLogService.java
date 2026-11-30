package com.onboarding.service;

import com.onboarding.config.CurrentUser;
import com.onboarding.model.ActivityLog;
import com.onboarding.repository.ActivityLogRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

/** Records who did what. Other services call log(...) after every important change. */
@Service
public class ActivityLogService {

    private final ActivityLogRepository repository;

    public ActivityLogService(ActivityLogRepository repository) {
        this.repository = repository;
    }

    // The user is taken from the current request's login token
    public void log(String action, String entityType, Long entityId) {
        repository.save(new ActivityLog(CurrentUser.usernameOrAnonymous(), action, entityType, entityId));
    }

    // Newest first. limit is kept between 1 and 500.
    public List<ActivityLog> latest(int limit) {
        int size = Math.max(1, Math.min(limit, 500));
        return repository.findAll(PageRequest.of(0, size, Sort.by(Sort.Direction.DESC, "timestamp", "id"))).getContent();
    }
}
