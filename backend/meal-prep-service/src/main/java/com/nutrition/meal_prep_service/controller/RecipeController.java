package com.nutrition.meal_prep_service.controller;

import com.nutrition.meal_prep_service.dto.RecipeCreateDTO;
import com.nutrition.meal_prep_service.dto.RecipeDTO;
import com.nutrition.meal_prep_service.service.IRecipeService;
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
@RequestMapping("/api/recipes")
@RequiredArgsConstructor
public class RecipeController {

    private final IRecipeService recipeService;

    @PostMapping
    public ResponseEntity<RecipeDTO> createRecipe(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody RecipeCreateDTO dto) {
        RecipeDTO created = recipeService.createRecipe(jwt.getSubject(), dto);
        return new ResponseEntity<>(created, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<RecipeDTO>> getAllRecipes(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(recipeService.getAllRecipes(jwt.getSubject()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RecipeDTO> getRecipeById(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(recipeService.getRecipeById(id, jwt.getSubject()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<RecipeDTO> updateRecipe(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody RecipeCreateDTO dto) {
        return ResponseEntity.ok(recipeService.updateRecipe(id, jwt.getSubject(), dto));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteRecipe(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        recipeService.deleteRecipe(id, jwt.getSubject());
        return ResponseEntity.noContent().build();
    }
}