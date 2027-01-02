package com.gettogether.users;

import com.gettogether.shared.EventCategory;
import com.gettogether.shared.LikePattern;
import com.gettogether.users.internal.User;
import com.gettogether.users.internal.Role;
import com.gettogether.users.internal.UserRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
public class UsersApi {

    private final UserRepository userRepository;

    UsersApi(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public Optional<UserSummary> findById(Long id) {
        return userRepository.findById(id).map(UsersApi::toSummary);
    }

    public List<UserSummary> findByIds(Collection<Long> ids) {
        return userRepository.findAllById(ids).stream().map(UsersApi::toSummary).toList();
    }

    public boolean isAdmin(Long id) {
        return userRepository.existsByIdAndRole(id, Role.ADMIN);
    }

    public boolean exists(Long id) {
        return userRepository.existsById(id);
    }

    public List<UserSummary> searchByName(String text, Long excludedUserId, int limit) {
        return userRepository.searchByDisplayName(LikePattern.escape(text), excludedUserId, limit).stream()
                .map(UsersApi::toSummary)
                .toList();
    }

    /**
     * Ids of every user whose display name contains the text, ignoring case. The characters %, _ and \ in the text
     * are matched literally.
     */
    @Transactional(readOnly = true)
    public List<Long> findIdsByNameContaining(String text) {
        return userRepository.findIdsByDisplayName(LikePattern.escape(text));
    }

    private static UserSummary toSummary(User user) {
        return new UserSummary(user.getId(), user.getDisplayName(), user.getAvatarUrl(), user.getCity());
    }

    @Transactional(readOnly = true)
    public Set<EventCategory> preferredCategories(Long userId) {
        return userRepository.findById(userId)
                .map(User::getPreferredCategories)
                .orElse(Set.of());
    }

    @Transactional(readOnly = true)
    public List<Long> usersPreferring(EventCategory category) {
        return userRepository.findIdsByPreferredCategory(category);
    }
}
