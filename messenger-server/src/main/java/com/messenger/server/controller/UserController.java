
package com.messenger.server.controller;
import org.springframework.web.bind.annotation.GetMapping;
import com.messenger.server.dto.UserResponse;
import com.messenger.server.entity.User;
import com.messenger.server.repository.UserRepository;
import com.messenger.server.service.UserService;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final UserRepository userRepository;

    public UserController(
            UserService userService,
            UserRepository userRepository
    ) {
        this.userService = userService;
        this.userRepository = userRepository;
    }

    // Получение списка всех пользователей, кроме текущего

    @GetMapping("/search")
    public List<UserResponse> searchUsers(
            @RequestParam("query") String query,
            Principal principal
    ) {

        if (principal == null) {
            throw new AccessDeniedException("User is not authenticated");
        }

        User currentUser = userRepository.findByUsername(principal.getName())
                .orElseThrow(() ->
                        new AccessDeniedException("User not found"));

        return userService.searchUsers(query, currentUser.getId());
    }

    @GetMapping("/me")
    public UserResponse getCurrentUser(Principal principal) {

        if (principal == null) {
            throw new AccessDeniedException("User is not authenticated");
        }

        User currentUser = userRepository.findByUsername(principal.getName())
                .orElseThrow(() ->
                        new AccessDeniedException("User not found"));

        return new UserResponse(
                currentUser,
                userService.getUserStatus(currentUser.getUsername())
        );
    }

}
