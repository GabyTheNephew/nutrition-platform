package com.nutrition.meal_prep_service.service;

import com.nutrition.meal_prep_service.client.FoodCatalogClient;
import com.nutrition.meal_prep_service.dto.RecipeCreateDTO;
import com.nutrition.meal_prep_service.dto.RecipeDTO;
import com.nutrition.meal_prep_service.dto.RecipeIngredientCreateDTO;
import com.nutrition.meal_prep_service.dto.external.FoodItemDTO;
import com.nutrition.meal_prep_service.entity.Recipe;
import com.nutrition.meal_prep_service.entity.RecipeIngredient;
import com.nutrition.meal_prep_service.exception.BusinessException;
import com.nutrition.meal_prep_service.exception.ResourceNotFoundException;
import com.nutrition.meal_prep_service.mapper.RecipeMapper;
import com.nutrition.meal_prep_service.repository.RecipeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RecipeService implements IRecipeService {

    private final RecipeRepository recipeRepository;
    private final RecipeMapper recipeMapper;
    private final FoodCatalogClient foodCatalogClient;

    @Override
    @Transactional
    public RecipeDTO updateRecipe(UUID id, String userId, RecipeCreateDTO dto) {
        Recipe recipe = recipeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe with ID " + id + " was not found."));

        if (!recipe.getUserId().equals(userId)) {
            throw new AccessDeniedException("You are not allowed to modify another user's recipe.");
        }

        if (recipeRepository.existsByNameIgnoreCaseAndUserIdAndIdNot(dto.getName(), userId, id)) {
            throw new BusinessException("Recipe with name '" + dto.getName() + "' already exists.");
        }

        recipe.setName(dto.getName());
        recipe.setInstructions(dto.getInstructions());
        recipe.setServings(dto.getServings() != null ? dto.getServings() : 1);

        recipe.setTotalCalories(0.0);
        recipe.setTotalProtein(0.0);
        recipe.setTotalCarbohydrates(0.0);
        recipe.setTotalFat(0.0);
        recipe.getIngredients().clear();

        for (RecipeIngredientCreateDTO ingDto : dto.getIngredients()) {
            FoodItemDTO food = foodCatalogClient.getFoodById(ingDto.getFoodItemId());
            double multiplier = ingDto.getQuantityGrams() / 100.0;

            recipe.setTotalCalories(recipe.getTotalCalories() + (food.getCalories() * multiplier));
            recipe.setTotalProtein(recipe.getTotalProtein() + (food.getProtein() * multiplier));
            recipe.setTotalCarbohydrates(recipe.getTotalCarbohydrates() + (food.getCarbohydrates() * multiplier));
            recipe.setTotalFat(recipe.getTotalFat() + (food.getFat() * multiplier));

            RecipeIngredient ingredient = RecipeIngredient.builder()
                    .foodItemId(food.getId())
                    .foodName(food.getName())
                    .quantityGrams(ingDto.getQuantityGrams())
                    .build();

            recipe.addIngredient(ingredient);
        }

        Recipe updated = recipeRepository.save(recipe);
        return recipeMapper.toDTO(updated);
    }

    @Override
    @Transactional
    public RecipeDTO createRecipe(String userId, RecipeCreateDTO dto) {
        if (recipeRepository.existsByNameIgnoreCaseAndUserId(dto.getName(), userId)) {
            throw new BusinessException("Recipe with name '" + dto.getName() + "' already exists.");
        }

        Recipe recipe = Recipe.builder()
                .userId(userId)
                .name(dto.getName())
                .instructions(dto.getInstructions())
                .servings(dto.getServings() != null ? dto.getServings() : 1)
                .totalCalories(0.0)
                .totalProtein(0.0)
                .totalCarbohydrates(0.0)
                .totalFat(0.0)
                .build();

        for (RecipeIngredientCreateDTO ingDto : dto.getIngredients()) {
            FoodItemDTO food = foodCatalogClient.getFoodById(ingDto.getFoodItemId());
            double multiplier = ingDto.getQuantityGrams() / 100.0;

            recipe.setTotalCalories(recipe.getTotalCalories() + (food.getCalories() * multiplier));
            recipe.setTotalProtein(recipe.getTotalProtein() + (food.getProtein() * multiplier));
            recipe.setTotalCarbohydrates(recipe.getTotalCarbohydrates() + (food.getCarbohydrates() * multiplier));
            recipe.setTotalFat(recipe.getTotalFat() + (food.getFat() * multiplier));

            RecipeIngredient ingredient = RecipeIngredient.builder()
                    .foodItemId(food.getId())
                    .foodName(food.getName())
                    .quantityGrams(ingDto.getQuantityGrams())
                    .build();

            recipe.addIngredient(ingredient);
        }

        Recipe savedRecipe = recipeRepository.save(recipe);
        return recipeMapper.toDTO(savedRecipe);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecipeDTO> getAllRecipes(String userId) {
        return recipeRepository.findAllByUserId(userId).stream()
                .map(recipeMapper::toDTO)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public RecipeDTO getRecipeById(UUID id, String userId) {
        Recipe recipe = recipeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe with ID " + id + " was not found."));

        if (!recipe.getUserId().equals(userId)) {
            throw new AccessDeniedException("You are not allowed to access another user's recipe.");
        }

        return recipeMapper.toDTO(recipe);
    }

    @Override
    @Transactional
    public void deleteRecipe(UUID id, String userId) {
        Recipe recipe = recipeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe with ID " + id + " was not found."));

        if (!recipe.getUserId().equals(userId)) {
            throw new AccessDeniedException("You are not allowed to delete another user's recipe.");
        }

        recipeRepository.delete(recipe);
    }
}