import { Routes } from '@angular/router';
import { authGuardFn } from '@auth0/auth0-angular';

import { onboardingGuardFn } from './core/guards/onboarding.guard';

export const routes: Routes = [
  { path: '', redirectTo: 'foods', pathMatch: 'full' },
  {
    path: 'foods',
    canActivate: [authGuardFn, onboardingGuardFn],
    loadComponent: () =>
      import('./features/food-catalog/pages/food-catalog-page/food-catalog-page.component').then(
        (m) => m.FoodCatalogPageComponent
      ),
  },
  {
    path: 'recipes',
    canActivate: [authGuardFn, onboardingGuardFn],
    loadComponent: () =>
      import('./features/meal-prep/pages/recipe-list-page.component/recipe-list-page.component').then(
        (m) => m.RecipeListPageComponent
      ),
  },
  {
    path: 'recipes/new',
    canActivate: [authGuardFn, onboardingGuardFn],
    loadComponent: () =>
      import('./features/meal-prep/components/recipe-form.component/recipe-form.component').then(
        (m) => m.RecipeFormComponent
      ),
  },
  {
    path: 'meal-planner',
    canActivate: [authGuardFn, onboardingGuardFn],
    loadComponent: () =>
      import('./features/meal-prep/pages/meal-planner-page.component/meal-planner-page.component').then(
        (m) => m.MealPlannerPageComponent
      ),
  },
  {
    path: 'onboarding',
    canActivate: [authGuardFn],
    loadComponent: () =>
      import('./features/user-profile/pages/onboarding-page.component/onboarding-page.component').then(
        (m) => m.OnboardingPageComponent
      ),
  },
  {
    path: 'ai-recipes',
    canActivate: [authGuardFn, onboardingGuardFn],
    loadComponent: () =>
      import('./features/ai-recipe-generator/pages/ai-recipe-generator-page.component/ai-recipe-generator-page.component').then(
        (m) => m.AiRecipeGeneratorPageComponent
      ),
  },
];