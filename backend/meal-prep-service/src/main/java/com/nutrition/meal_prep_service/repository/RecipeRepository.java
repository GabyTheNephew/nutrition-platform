package com.nutrition.meal_prep_service.repository;

import com.nutrition.meal_prep_service.entity.Recipe;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface RecipeRepository extends JpaRepository<Recipe, UUID> {
    List<Recipe> findAllByUserId(String userId);
    boolean existsByNameIgnoreCaseAndUserId(String name, String userId);
    boolean existsByNameIgnoreCaseAndUserIdAndIdNot(String name, String userId, UUID id);
}