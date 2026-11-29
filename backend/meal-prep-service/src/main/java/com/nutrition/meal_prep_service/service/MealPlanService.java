package com.nutrition.meal_prep_service.service;

import com.nutrition.meal_prep_service.dto.*;
import com.nutrition.meal_prep_service.entity.*;
import com.nutrition.meal_prep_service.exception.BusinessException;
import com.nutrition.meal_prep_service.exception.ResourceNotFoundException;
import com.nutrition.meal_prep_service.mapper.MealPlanMapper;
import com.nutrition.meal_prep_service.repository.GroceryPriceHistoryRepository;
import com.nutrition.meal_prep_service.repository.MealPlanRepository;
import com.nutrition.meal_prep_service.repository.RecipeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class MealPlanService implements IMealPlanService {

    private final MealPlanRepository mealPlanRepository;
    private final RecipeRepository recipeRepository;
    private final GroceryPriceHistoryRepository priceHistoryRepository;
    private final MealPlanMapper mealPlanMapper;

    @Override
    @Transactional
    public MealPlanDTO createMealPlan(String userId, MealPlanCreateDTO dto) {
        if (dto.getEndDate().isBefore(dto.getStartDate())) {
            throw new BusinessException("End date cannot be before start date.");
        }

        MealPlan mealPlan = MealPlan.builder()
                .userId(userId)
                .name(dto.getName())
                .startDate(dto.getStartDate())
                .endDate(dto.getEndDate())
                .build();

        for (MealPlanItemCreateDTO itemDto : dto.getItems()) {
            if (itemDto.getConsumeDate().isBefore(dto.getStartDate()) || itemDto.getConsumeDate().isAfter(dto.getEndDate())) {
                throw new BusinessException("Meal date (" + itemDto.getConsumeDate() + ") must be between "
                        + dto.getStartDate() + " and " + dto.getEndDate() + ".");
            }

            Recipe recipe = recipeRepository.findById(itemDto.getRecipeId())
                    .orElseThrow(() -> new ResourceNotFoundException("Recipe not found: " + itemDto.getRecipeId()));

            if (!recipe.getUserId().equals(userId)) {
                throw new AccessDeniedException("You are not allowed to use another user's recipe in your meal plan.");
            }

            MealPlanItem mealPlanItem = MealPlanItem.builder()
                    .recipe(recipe)
                    .mealType(itemDto.getMealType())
                    .consumeDate(itemDto.getConsumeDate())
                    .servings(itemDto.getServings() != null ? itemDto.getServings() : 1)
                    .build();

            mealPlan.addItem(mealPlanItem);
        }

        MealPlan savedPlan = mealPlanRepository.save(mealPlan);
        return mealPlanMapper.toDTO(savedPlan);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MealPlanDTO> getAllMealPlans(String userId) {
        return mealPlanRepository.findAllByUserId(userId).stream()
                .map(mealPlanMapper::toDTO)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public MealPlanDTO getMealPlanById(UUID id, String userId) {
        MealPlan mealPlan = mealPlanRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meal plan with ID " + id + " was not found."));

        if (!mealPlan.getUserId().equals(userId)) {
            throw new AccessDeniedException("You are not allowed to access another user's meal plan.");
        }

        return mealPlanMapper.toDTO(mealPlan);
    }

    @Override
    @Transactional(readOnly = true)
    public ShoppingListResponseDTO generateShoppingList(UUID mealPlanId, String userId) {
        MealPlan mealPlan = mealPlanRepository.findById(mealPlanId)
                .orElseThrow(() -> new ResourceNotFoundException("Meal plan with ID " + mealPlanId + " was not found."));

        if (!mealPlan.getUserId().equals(userId)) {
            throw new AccessDeniedException("You are not allowed to generate a shopping list for another user's meal plan.");
        }

        Map<UUID, ShoppingListResponseDTO.ShoppingListItemDTO> aggregatedMap = new HashMap<>();

        for (MealPlanItem planItem : mealPlan.getItems()) {
            Recipe recipe = planItem.getRecipe();
            int servingsAtThisMeal = (planItem.getServings() != null) ? planItem.getServings() : 1;

            for (RecipeIngredient ingredient : recipe.getIngredients()) {
                UUID foodId = ingredient.getFoodItemId();
                double scaledQuantity = ingredient.getQuantityGrams() * servingsAtThisMeal;

                aggregatedMap.putIfAbsent(foodId, ShoppingListResponseDTO.ShoppingListItemDTO.builder()
                        .foodItemId(foodId)
                        .foodName(ingredient.getFoodName())
                        .totalQuantityGrams(0.0)
                        .build());

                ShoppingListResponseDTO.ShoppingListItemDTO currentItem = aggregatedMap.get(foodId);
                currentItem.setTotalQuantityGrams(currentItem.getTotalQuantityGrams() + scaledQuantity);
            }
        }

        double totalPlanCost = 0.0;
        for (ShoppingListResponseDTO.ShoppingListItemDTO item : aggregatedMap.values()) {
            Optional<GroceryPriceHistory> lastPriceOpt = priceHistoryRepository
                    .findTopByFoodItemIdOrderByRecordedDateDesc(item.getFoodItemId());

            if (lastPriceOpt.isPresent()) {
                double pricePer100g = lastPriceOpt.get().getPricePer100g();
                double estimatedCost = (item.getTotalQuantityGrams() / 100.0) * pricePer100g;
                item.setEstimatedItemCost(estimatedCost);
                totalPlanCost += estimatedCost;
            }
        }

        return ShoppingListResponseDTO.builder()
                .mealPlanId(mealPlan.getId())
                .mealPlanName(mealPlan.getName())
                .estimatedTotalCost(totalPlanCost)
                .items(new ArrayList<>(aggregatedMap.values()))
                .build();
    }

    @Override
    @Transactional
    public GroceryPriceDTO recordGroceryPrice(GroceryPriceCreateDTO dto) {
        GroceryPriceHistory history = GroceryPriceHistory.builder()
                .foodItemId(dto.getFoodItemId())
                .pricePer100g(dto.getPricePer100g())
                .recordedDate(dto.getRecordedDate())
                .build();

        GroceryPriceHistory saved = priceHistoryRepository.save(history);

        return GroceryPriceDTO.builder()
                .id(saved.getId())
                .foodItemId(saved.getFoodItemId())
                .pricePer100g(saved.getPricePer100g())
                .recordedDate(saved.getRecordedDate())
                .build();
    }

    @Override
    @Transactional
    public void deleteMealPlan(UUID id, String userId) {
        MealPlan mealPlan = mealPlanRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meal plan with ID " + id + " was not found."));

        if (!mealPlan.getUserId().equals(userId)) {
            throw new AccessDeniedException("You are not allowed to delete another user's meal plan.");
        }

        mealPlanRepository.delete(mealPlan);
    }
}