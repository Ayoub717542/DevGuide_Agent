package com.example.DevTutor.dto.user;
import com.example.DevTutor.enums.Roles;
import com.example.DevTutor.enums.SubscriptionStatus;
import lombok.*;
import java.time.Instant;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor

public class UserResponse {
    private Long id;
    private String name;
    private String email;
    private Roles role;
    private LocalDateTime createdAt;
    private boolean githubConnected;
    private boolean trelloConnected;
    private boolean emailVerified;
    private boolean pro;
    private SubscriptionStatus subscriptionStatus;
    private Instant cancelEffectiveAt;
}
