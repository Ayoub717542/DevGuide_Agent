package com.example.DevTutor.service;

import com.example.DevTutor.entity.User;
import com.example.DevTutor.enums.Roles;
import com.example.DevTutor.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneOffset;

@Service
public class UsageLimitService {

    private final UserRepository userRepository;
    private final int freeMessagesPerDay;
    private final int proMessagesPerDay;
    private final int freeGithubMessagesPerDay;

    public UsageLimitService(UserRepository userRepository,
                             @Value("${app.limits.free-messages-per-day}") int freeMessagesPerDay,
                             @Value("${app.limits.pro-messages-per-day}") int proMessagesPerDay,
                             @Value("${app.limits.free-github-messages-per-day}") int freeGithubMessagesPerDay) {
        this.userRepository = userRepository;
        this.freeMessagesPerDay = freeMessagesPerDay;
        this.proMessagesPerDay = proMessagesPerDay;
        this.freeGithubMessagesPerDay = freeGithubMessagesPerDay;
    }

    public boolean useOneMessage(String email) {
        User user = findUser(email);
        if (user.getRole() == Roles.ADMIN) {
            return true;
        }

        boolean pro = user.hasProAccess();
        int limit = pro ? proMessagesPerDay : freeMessagesPerDay;

        if (userRepository.useOneMessage(user.getId(), today(), limit) == 0) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "You reached your daily message limit. It resets at midnight UTC.");
        }
        return pro;
    }

    public void useOnePdfUpload(String email) {
        User user = findUser(email);
        if (user.hasProAccess()) {
            return;
        }
        if (userRepository.usePdfUpload(user.getId(), today()) == 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "The free plan allows 1 PDF per day. Upgrade to Pro for more.");
        }
    }

    public boolean useOneGithubMessage(String email) {
        User user = findUser(email);
        if (user.hasProAccess()) {
            return true;
        }
        return userRepository.useGithubMessage(user.getId(), today(), freeGithubMessagesPerDay) == 1;
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneOffset.UTC);
    }
}
