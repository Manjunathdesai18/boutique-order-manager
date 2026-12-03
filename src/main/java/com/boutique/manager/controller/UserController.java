package com.boutique.manager.controller;

import com.boutique.manager.dto.CreateUserRequest;
import com.boutique.manager.dto.UpdateUserRequest;
import com.boutique.manager.dto.UserDto;
import com.boutique.manager.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public List<UserDto> listUsers() {
        return userService.listUsers();
    }

    @PostMapping
    public ResponseEntity<UserDto> createUser(@Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.createUser(request));
    }

    @PostMapping("/{id}/reset-password")
    public org.springframework.http.ResponseEntity<java.util.Map<String, Object>> resetPassword(@PathVariable Long id, @RequestBody java.util.Map<String, String> body) {
        userService.resetPassword(id, body.getOrDefault("password", body.getOrDefault("newPassword", "")));
        return org.springframework.http.ResponseEntity.ok(java.util.Map.of("reset", true));
    }

    @PatchMapping("/{id}")
    public UserDto updateUser(@PathVariable Long id,
                              @RequestBody UpdateUserRequest request,
                              Authentication authentication) {
        return userService.updateRoleOrStatus(
                id,
                request.role(),
                request.active(),
                authentication != null ? authentication.getName() : "");
    }
}
