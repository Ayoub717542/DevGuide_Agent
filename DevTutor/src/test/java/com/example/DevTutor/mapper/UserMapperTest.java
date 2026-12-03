package com.example.DevTutor.mapper;

import com.example.DevTutor.dto.user.UserResponse;
import com.example.DevTutor.entity.User;
import com.example.DevTutor.enums.SubscriptionStatus;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserMapperTest {

    private final UserMapper mapper = Mappers.getMapper(UserMapper.class);

    @Test
    void sendsSubscriptionStateToTheFrontend() {
        Instant end = Instant.now().plusSeconds(86_400);
        User user = new User();
        user.setSubscriptionStatus(SubscriptionStatus.ACTIVE);
        user.setCancelEffectiveAt(end);

        UserResponse response = mapper.toResponse(user);

        assertTrue(response.isPro());
        assertEquals(SubscriptionStatus.ACTIVE, response.getSubscriptionStatus());
        assertEquals(end, response.getCancelEffectiveAt());
    }

    @Test
    void freeUserHasNoSubscription() {
        UserResponse response = mapper.toResponse(new User());

        assertNull(response.getSubscriptionStatus());
        assertNull(response.getCancelEffectiveAt());
    }
}
