package com.nutrition.user_service.controller;

import com.nutrition.user_service.dto.UserProfileCreateDTO;
import com.nutrition.user_service.dto.UserProfileDTO;
import com.nutrition.user_service.service.IUserProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/user-profile")
@RequiredArgsConstructor
public class UserProfileController {

    private final IUserProfileService userProfileService;

    @PostMapping
    public ResponseEntity<UserProfileDTO> createProfile(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UserProfileCreateDTO request) {
        UserProfileDTO created = userProfileService.createProfile(jwt.getSubject(), request);
        return new ResponseEntity<>(created, HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    public ResponseEntity<UserProfileDTO> updateProfile(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UserProfileCreateDTO request) {
        UserProfileDTO updated = userProfileService.updateProfile(id, jwt.getSubject(), request);
        return ResponseEntity.ok(updated);
    }

    @GetMapping({"/active", "/me"})
    public ResponseEntity<UserProfileDTO> getMyProfile(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(userProfileService.getProfileByUserId(jwt.getSubject()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteProfile(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        userProfileService.deleteProfile(id, jwt.getSubject());
        return ResponseEntity.noContent().build();
    }
}