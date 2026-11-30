package com.gettogether.users.internal;

import com.gettogether.shared.EventCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    boolean existsByEmailIgnoreCase(String email);

    Optional<User> findByEmailIgnoreCase(String email);

    @Query("select u.id from User u join u.preferredCategories c where c = :category")
    List<Long> findIdsByPreferredCategory(EventCategory category);
}
