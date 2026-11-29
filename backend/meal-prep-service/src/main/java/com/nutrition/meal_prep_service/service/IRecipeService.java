package com.nutrition.meal_prep_service.service;

import com.nutrition.meal_prep_service.dto.RecipeCreateDTO;
import com.nutrition.meal_prep_service.dto.RecipeDTO;

import java.util.List;
import java.util.UUID;

public interface IRecipeService {
    RecipeDTO createRecipe(String userId, RecipeCreateDTO dto);
    RecipeDTO updateRecipe(UUID id, String userId, RecipeCreateDTO dto);
    List<RecipeDTO> getAllRecipes(String userId);
    RecipeDTO getRecipeById(UUID id, String userId);
    void deleteRecipe(UUID id, String userId);
}