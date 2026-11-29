package com.nutrition.user_service.service;

import com.nutrition.user_service.dto.UserProfileCreateDTO;
import com.nutrition.user_service.dto.UserProfileDTO;

import java.util.UUID;

public interface IUserProfileService {
    UserProfileDTO createProfile(String userId, UserProfileCreateDTO dto);
    UserProfileDTO updateProfile(UUID profileId, String userId, UserProfileCreateDTO dto);
    UserProfileDTO getProfileByUserId(String userId);
    void deleteProfile(UUID profileId, String userId);
}