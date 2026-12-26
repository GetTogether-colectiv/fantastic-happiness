package com.gettogether.users.internal;

import com.gettogether.shared.EventCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    boolean existsByEmailIgnoreCase(String email);

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByIdAndRole(Long id, Role role);

    @Query(value = """
            SELECT * FROM users
            WHERE display_name ILIKE '%' || :pattern || '%' ESCAPE '\\'
              AND id <> :excludedUserId
            ORDER BY display_name, id
            LIMIT :limit
            """, nativeQuery = true)
    List<User> searchByDisplayName(String pattern, Long excludedUserId, int limit);

    @Query(value = """
            SELECT id FROM users
            WHERE display_name ILIKE '%' || :pattern || '%' ESCAPE '\\'
            """, nativeQuery = true)
    List<Long> findIdsByDisplayName(String pattern);

    @Query("select u.id from User u join u.preferredCategories c where c = :category")
    List<Long> findIdsByPreferredCategory(EventCategory category);
}
