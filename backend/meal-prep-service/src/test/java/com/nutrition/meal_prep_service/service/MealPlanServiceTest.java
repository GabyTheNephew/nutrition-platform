package com.nutrition.meal_prep_service.service;

import com.nutrition.meal_prep_service.dto.MealPlanCreateDTO;
import com.nutrition.meal_prep_service.dto.MealPlanItemCreateDTO;
import com.nutrition.meal_prep_service.dto.ShoppingListResponseDTO;
import com.nutrition.meal_prep_service.entity.GroceryPriceHistory;
import com.nutrition.meal_prep_service.entity.MealPlan;
import com.nutrition.meal_prep_service.entity.MealPlanItem;
import com.nutrition.meal_prep_service.entity.Recipe;
import com.nutrition.meal_prep_service.entity.RecipeIngredient;
import com.nutrition.meal_prep_service.enums.MealType;
import com.nutrition.meal_prep_service.exception.BusinessException;
import com.nutrition.meal_prep_service.mapper.MealPlanMapper;
import com.nutrition.meal_prep_service.repository.GroceryPriceHistoryRepository;
import com.nutrition.meal_prep_service.repository.MealPlanRepository;
import com.nutrition.meal_prep_service.repository.RecipeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MealPlanServiceTest {

    private static final String OWNER_ID = "auth0|owner-1";
    private static final String OTHER_USER_ID = "auth0|attacker-2";

    @Mock
    private MealPlanRepository mealPlanRepository;

    @Mock
    private RecipeRepository recipeRepository;

    @Mock
    private GroceryPriceHistoryRepository priceHistoryRepository;

    @Mock
    private MealPlanMapper mealPlanMapper;

    @InjectMocks
    private MealPlanService mealPlanService;

    @Test
    void createMealPlanThrowsWhenEndDateIsBeforeStartDate() {
        MealPlanCreateDTO dto = MealPlanCreateDTO.builder()
                .name("Invalid Plan")
                .startDate(LocalDate.of(2026, 12, 20))
                .endDate(LocalDate.of(2026, 12, 18))
                .items(List.of())
                .build();

        assertThrows(BusinessException.class, () -> mealPlanService.createMealPlan(OWNER_ID, dto));
    }

    @Test
    void createMealPlanThrowsWhenConsumeDateIsOutsidePlanRange() {
        MealPlanItemCreateDTO item = MealPlanItemCreateDTO.builder()
                .recipeId(UUID.randomUUID())
                .mealType(MealType.LUNCH)
                .consumeDate(LocalDate.of(2026, 12, 10))
                .servings(1)
                .build();
        MealPlanCreateDTO dto = MealPlanCreateDTO.builder()
                .name("Week Plan")
                .startDate(LocalDate.of(2026, 12, 18))
                .endDate(LocalDate.of(2026, 12, 24))
                .items(List.of(item))
                .build();

        assertThrows(BusinessException.class, () -> mealPlanService.createMealPlan(OWNER_ID, dto));
    }

    @Test
    void generateShoppingListAggregatesQuantitiesAndEstimatesCost() {
        UUID planId = UUID.randomUUID();
        UUID chickenId = UUID.randomUUID();
        UUID riceId = UUID.randomUUID();

        Recipe lunchRecipe = Recipe.builder()
                .id(UUID.randomUUID())
                .userId(OWNER_ID)
                .name("Chicken & Rice")
                .ingredients(List.of(
                        RecipeIngredient.builder().foodItemId(chickenId).foodName("Chicken Breast").quantityGrams(150.0).build(),
                        RecipeIngredient.builder().foodItemId(riceId).foodName("Basmati Rice").quantityGrams(100.0).build()
                ))
                .build();

        Recipe dinnerRecipe = Recipe.builder()
                .id(UUID.randomUUID())
                .userId(OWNER_ID)
                .name("Grilled Chicken")
                .ingredients(List.of(
                        RecipeIngredient.builder().foodItemId(chickenId).foodName("Chicken Breast").quantityGrams(200.0).build()
                ))
                .build();

        MealPlan plan = MealPlan.builder()
                .id(planId)
                .userId(OWNER_ID)
                .name("Test Plan")
                .items(List.of(
                        MealPlanItem.builder().recipe(lunchRecipe).mealType(MealType.LUNCH).servings(2).build(),
                        MealPlanItem.builder().recipe(dinnerRecipe).mealType(MealType.DINNER).servings(1).build()
                ))
                .build();

        when(mealPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
        when(priceHistoryRepository.findTopByFoodItemIdOrderByRecordedDateDesc(chickenId))
                .thenReturn(Optional.of(GroceryPriceHistory.builder().foodItemId(chickenId).pricePer100g(3.5).build()));
        when(priceHistoryRepository.findTopByFoodItemIdOrderByRecordedDateDesc(riceId))
                .thenReturn(Optional.empty());

        ShoppingListResponseDTO result = mealPlanService.generateShoppingList(planId, OWNER_ID);

        assertEquals(2, result.getItems().size());
        assertEquals(17.5, result.getEstimatedTotalCost(), 0.001);

        var chickenItem = result.getItems().stream()
                .filter(i -> i.getFoodItemId().equals(chickenId))
                .findFirst().orElseThrow();
        assertEquals(500.0, chickenItem.getTotalQuantityGrams(), 0.001);
        assertEquals(17.5, chickenItem.getEstimatedItemCost(), 0.001);

        var riceItem = result.getItems().stream()
                .filter(i -> i.getFoodItemId().equals(riceId))
                .findFirst().orElseThrow();
        assertEquals(200.0, riceItem.getTotalQuantityGrams(), 0.001);
        assertNull(riceItem.getEstimatedItemCost());
    }

    @Test
    void getMealPlanByIdRejectsDifferentUser() {
        UUID planId = UUID.randomUUID();
        MealPlan plan = MealPlan.builder().id(planId).userId(OWNER_ID).name("Private Plan").build();

        when(mealPlanRepository.findById(planId)).thenReturn(Optional.of(plan));

        assertThrows(AccessDeniedException.class, () -> mealPlanService.getMealPlanById(planId, OTHER_USER_ID));
    }
}