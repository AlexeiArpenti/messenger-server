
package com.messenger.server.service;

import com.messenger.server.dto.UserResponse;
import com.messenger.server.entity.User;
import com.messenger.server.repository.UserRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PresenceService presenceService;

    public UserService(
            UserRepository userRepository,
            PresenceService presenceService
    ) {
        this.userRepository = userRepository;
        this.presenceService = presenceService;
    }

    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder();

    public List<UserResponse> searchUsers(String query, Long currentUserId) {

        if (query == null || query.isBlank()) {
            return List.of();
        }

        List<User> users = userRepository.searchUsers(
                query.trim(),
                currentUserId
        );

        return users.stream()
                .map(user -> new UserResponse(
                        user,
                        presenceService.getUserStatus(user.getUsername())
                ))
                .toList();
    }
    @Transactional
    public User register(String username, String email, String password) {

        if (userRepository.existsByUsername(username)) {
            throw new IllegalArgumentException("Username is already taken");
        }

        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email is already registered");
        }

        String encodedPassword = passwordEncoder.encode(password);

        User user = new User(username, email, encodedPassword);

        return userRepository.save(user);
    }

    public String getUserStatus(String username) {
        return presenceService.getUserStatus(username);
    }

}
