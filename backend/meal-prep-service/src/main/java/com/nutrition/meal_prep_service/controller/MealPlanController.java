package com.nutrition.meal_prep_service.controller;

import com.nutrition.meal_prep_service.dto.*;
import com.nutrition.meal_prep_service.service.IMealPlanService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/meal-plans")
@RequiredArgsConstructor
public class MealPlanController {

    private final IMealPlanService mealPlanService;

    @PostMapping
    public ResponseEntity<MealPlanDTO> createMealPlan(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody MealPlanCreateDTO dto) {
        MealPlanDTO created = mealPlanService.createMealPlan(jwt.getSubject(), dto);
        return new ResponseEntity<>(created, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<MealPlanDTO>> getAllMealPlans(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(mealPlanService.getAllMealPlans(jwt.getSubject()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<MealPlanDTO> getMealPlanById(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(mealPlanService.getMealPlanById(id, jwt.getSubject()));
    }

    @GetMapping("/{id}/shopping-list")
    public ResponseEntity<ShoppingListResponseDTO> getShoppingList(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(mealPlanService.generateShoppingList(id, jwt.getSubject()));
    }

    @PostMapping("/prices")
    public ResponseEntity<GroceryPriceDTO> recordGroceryPrice(@Valid @RequestBody GroceryPriceCreateDTO dto) {
        GroceryPriceDTO created = mealPlanService.recordGroceryPrice(dto);
        return new ResponseEntity<>(created, HttpStatus.CREATED);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteMealPlan(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        mealPlanService.deleteMealPlan(id, jwt.getSubject());
        return ResponseEntity.noContent().build();
    }
}