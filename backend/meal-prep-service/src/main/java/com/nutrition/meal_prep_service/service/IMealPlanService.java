package com.nutrition.meal_prep_service.service;

import com.nutrition.meal_prep_service.dto.*;

import java.util.List;
import java.util.UUID;

public interface IMealPlanService {
    MealPlanDTO createMealPlan(String userId, MealPlanCreateDTO dto);
    List<MealPlanDTO> getAllMealPlans(String userId);
    MealPlanDTO getMealPlanById(UUID id, String userId);
    ShoppingListResponseDTO generateShoppingList(UUID mealPlanId, String userId);
    GroceryPriceDTO recordGroceryPrice(GroceryPriceCreateDTO dto);
    void deleteMealPlan(UUID id, String userId);
}