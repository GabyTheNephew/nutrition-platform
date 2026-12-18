package com.nutrition.user_service.service;

import com.nutrition.user_service.enums.ActivityLevel;
import com.nutrition.user_service.enums.BmiCategory;
import com.nutrition.user_service.enums.FitnessGoal;
import com.nutrition.user_service.enums.Gender;
import com.nutrition.user_service.enums.GoalPace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NutritionCalculatorServiceTest {

    private final NutritionCalculatorService calculator = new NutritionCalculatorService();

    @Test
    void calculatesMaleModerateWeightLossCorrectly() {
        var result = calculator.calculate(
                Gender.MALE, 28, 180.0, 80.0,
                ActivityLevel.MODERATELY_ACTIVE, FitnessGoal.LOSE_WEIGHT, GoalPace.MODERATE
        );

        assertEquals(24.7, result.bmi());
        assertEquals(BmiCategory.NORMAL, result.bmiCategory());
        assertEquals(1790.0, result.bmr());
        assertEquals(2775.0, result.tdee());
        assertEquals(2220.0, result.targetCalories());
        assertEquals(160.0, result.targetProteinGrams());
        assertEquals(72.0, result.targetFatGrams());
        assertEquals(233.0, result.targetCarbsGrams());
    }

    @Test
    void calculatesFemaleConservativeMuscleGainCorrectly() {
        var result = calculator.calculate(
                Gender.FEMALE, 30, 165.0, 60.0,
                ActivityLevel.LIGHTLY_ACTIVE, FitnessGoal.GAIN_MUSCLE, GoalPace.CONSERVATIVE
        );

        assertEquals(22.0, result.bmi());
        assertEquals(BmiCategory.NORMAL, result.bmiCategory());
        assertEquals(1320.0, result.bmr());
        assertEquals(1815.0, result.tdee());
        assertEquals(1906.0, result.targetCalories());
        assertEquals(108.0, result.targetProteinGrams());
        assertEquals(60.0, result.targetFatGrams());
        assertEquals(234.0, result.targetCarbsGrams());
    }

    @Test
    void enforcesMinimum30gCarbsFloorWhenDeficitLeavesTooFewCalories() {
        var result = calculator.calculate(
                Gender.MALE, 60, 160.0, 120.0,
                ActivityLevel.SEDENTARY, FitnessGoal.LOSE_WEIGHT, GoalPace.AGGRESSIVE
        );

        assertEquals(46.9, result.bmi());
        assertEquals(BmiCategory.OBESE, result.bmiCategory());
        assertEquals(1715.0, result.targetCalories());
        assertEquals(240.0, result.targetProteinGrams());
        assertEquals(108.0, result.targetFatGrams());
        assertEquals(30.0, result.targetCarbsGrams());
    }

    @Test
    void defaultsNullGoalPaceToModerate() {
        var withNull = calculator.calculate(
                Gender.MALE, 28, 180.0, 80.0,
                ActivityLevel.MODERATELY_ACTIVE, FitnessGoal.LOSE_WEIGHT, null
        );
        var withModerate = calculator.calculate(
                Gender.MALE, 28, 180.0, 80.0,
                ActivityLevel.MODERATELY_ACTIVE, FitnessGoal.LOSE_WEIGHT, GoalPace.MODERATE
        );

        assertEquals(withModerate, withNull);
    }

    @ParameterizedTest
    @CsvSource({
            "18.4, UNDERWEIGHT",
            "18.5, NORMAL",
            "24.9, NORMAL",
            "25.0, OVERWEIGHT",
            "29.9, OVERWEIGHT",
            "30.0, OBESE"
    })
    void mapsBmiCategoryBoundaries(double bmi, BmiCategory expected) {
        assertEquals(expected, BmiCategory.fromBmi(bmi));
    }
}