package com.example.DevTutor.repository;

import com.example.DevTutor.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<User> findByVerificationTokenHash(String verificationTokenHash);

    Optional<User> findByResetTokenHash(String resetTokenHash);

    Optional<User> findByPaddleSubscriptionId(String paddleSubscriptionId);

    @Modifying
    @Transactional
    @Query("""
            update User u set
                u.messagesToday = case when u.messagesDate = :today then u.messagesToday + 1 else 1 end,
                u.messagesDate = :today
            where u.id = :userId
              and (u.messagesDate is null or u.messagesDate <> :today or u.messagesToday < :limit)
            """)
    int useOneMessage(@Param("userId") Long userId, @Param("today") LocalDate today, @Param("limit") int limit);

    @Modifying
    @Transactional
    @Query("""
            update User u set u.lastPdfUploadDate = :today
            where u.id = :userId
              and (u.lastPdfUploadDate is null or u.lastPdfUploadDate <> :today)
            """)
    int usePdfUpload(@Param("userId") Long userId, @Param("today") LocalDate today);

    @Modifying
    @Transactional
    @Query("""
            update User u set
                u.githubMessagesToday = case when u.githubMessagesDate = :today then u.githubMessagesToday + 1 else 1 end,
                u.githubMessagesDate = :today
            where u.id = :userId
              and (u.githubMessagesDate is null or u.githubMessagesDate <> :today or u.githubMessagesToday < :limit)
            """)
    int useGithubMessage(@Param("userId") Long userId, @Param("today") LocalDate today, @Param("limit") int limit);
}
