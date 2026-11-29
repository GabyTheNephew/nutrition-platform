package com.nutrition.user_service.service;

import com.nutrition.user_service.dto.UserProfileCreateDTO;
import com.nutrition.user_service.dto.UserProfileDTO;
import com.nutrition.user_service.entity.UserProfile;
import com.nutrition.user_service.enums.GoalPace;
import com.nutrition.user_service.exception.BusinessException;
import com.nutrition.user_service.exception.ResourceNotFoundException;
import com.nutrition.user_service.mapper.UserProfileMapper;
import com.nutrition.user_service.repository.IUserProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserProfileService implements IUserProfileService {

    private final IUserProfileRepository userProfileRepository;
    private final NutritionCalculatorService calculatorService;
    private final UserProfileMapper userProfileMapper;

    @Override
    @Transactional
    public UserProfileDTO createProfile(String userId, UserProfileCreateDTO dto) {
        if (userProfileRepository.findByUserId(userId).isPresent()) {
            throw new BusinessException("A profile already exists for this user.");
        }

        NutritionCalculatorService.CalculationResult calc = calculatorService.calculate(
                dto.getGender(),
                dto.getAge(),
                dto.getHeightCm(),
                dto.getWeightKg(),
                dto.getActivityLevel(),
                dto.getGoal(),
                dto.getGoalPace()
        );

        UserProfile newProfile = userProfileMapper.toEntity(userId, dto, calc);
        UserProfile saved = userProfileRepository.save(newProfile);

        return userProfileMapper.toDTO(saved);
    }

    @Override
    @Transactional
    public UserProfileDTO updateProfile(UUID profileId, String userId, UserProfileCreateDTO dto) {
        UserProfile existingProfile = userProfileRepository.findById(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Profile with ID " + profileId + " was not found."));

        if (!existingProfile.getUserId().equals(userId)) {
            throw new AccessDeniedException("You are not allowed to modify another user's profile.");
        }

        NutritionCalculatorService.CalculationResult calc = calculatorService.calculate(
                dto.getGender(),
                dto.getAge(),
                dto.getHeightCm(),
                dto.getWeightKg(),
                dto.getActivityLevel(),
                dto.getGoal(),
                dto.getGoalPace()
        );

        existingProfile.setDisplayName(dto.getDisplayName());
        existingProfile.setGender(dto.getGender());
        existingProfile.setAge(dto.getAge());
        existingProfile.setHeightCm(dto.getHeightCm());
        existingProfile.setWeightKg(dto.getWeightKg());
        existingProfile.setActivityLevel(dto.getActivityLevel());
        existingProfile.setGoal(dto.getGoal());
        existingProfile.setGoalPace(dto.getGoalPace() != null ? dto.getGoalPace() : GoalPace.MODERATE);
        existingProfile.setHealthConditions(dto.getHealthConditions() != null ? dto.getHealthConditions() : Set.of());
        existingProfile.setDietaryRestrictions(dto.getDietaryRestrictions() != null ? dto.getDietaryRestrictions() : Set.of());

        existingProfile.setBmi(calc.bmi());
        existingProfile.setBmiCategory(calc.bmiCategory());
        existingProfile.setBmr(calc.bmr());
        existingProfile.setTdee(calc.tdee());
        existingProfile.setTargetCalories(calc.targetCalories());
        existingProfile.setTargetProteinGrams(calc.targetProteinGrams());
        existingProfile.setTargetCarbsGrams(calc.targetCarbsGrams());
        existingProfile.setTargetFatGrams(calc.targetFatGrams());

        UserProfile updated = userProfileRepository.save(existingProfile);
        return userProfileMapper.toDTO(updated);
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileDTO getProfileByUserId(String userId) {
        UserProfile profile = userProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profile for user ID " + userId + " was not found."));
        return userProfileMapper.toDTO(profile);
    }

    @Override
    @Transactional
    public void deleteProfile(UUID profileId, String userId) {
        UserProfile existingProfile = userProfileRepository.findById(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Profile with ID " + profileId + " does not exist."));

        if (!existingProfile.getUserId().equals(userId)) {
            throw new AccessDeniedException("You are not allowed to delete another user's profile.");
        }

        userProfileRepository.delete(existingProfile);
    }
}