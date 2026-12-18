import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { FoodItem } from '../../models/food.model';
import {
  FoodApiService,
  FoodUpsertPayload,
} from '../../services/food-api.service';
import { PermissionService } from '../../../../core/services/permission.service';
import { extractErrorMessage } from '../../../../core/utils/error.util';

function nonBlankValidator(control: AbstractControl): ValidationErrors | null {
  const value = String(control.value ?? '');
  return value.trim().length > 0 ? null : { required: true };
}

@Component({
  selector: 'app-admin-foods-page',
  standalone: true,
  imports: [ReactiveFormsModule, DecimalPipe],
  templateUrl: './admin-foods-page.component.html',
  styleUrl: './admin-foods-page.component.scss',
})
export class AdminFoodsPageComponent implements OnInit {
  private fb = inject(FormBuilder);
  private foodApiService = inject(FoodApiService);
  permissionService = inject(PermissionService);

  foods = signal<FoodItem[]>([]);
  searchQuery = signal<string>('');
  isLoading = signal<boolean>(true);
  isSaving = signal<boolean>(false);
  deletingId = signal<string | null>(null);
  confirmDeleteId = signal<string | null>(null);

  isFormOpen = signal<boolean>(false);
  editingFoodId = signal<string | null>(null);

  errorMessage = signal<string>('');
  successMessage = signal<string>('');

  filteredFoods = computed(() => {
    const query = this.searchQuery().trim().toLowerCase();
    const list = this.foods();
    if (!query) {
      return list;
    }
    return list.filter((item) => item.name.toLowerCase().includes(query));
  });

  foodForm = this.fb.group({
    name: ['', [nonBlankValidator, Validators.maxLength(120)]],
    calories: [null as number | null, [Validators.min(0)]],
    protein: [0 as number | null, [Validators.required, Validators.min(0)]],
    carbohydrates: [0 as number | null, [Validators.required, Validators.min(0)]],
    fat: [0 as number | null, [Validators.required, Validators.min(0)]],
    fiber: [0 as number | null, [Validators.min(0)]],
  });

  ngOnInit(): void {
    this.loadFoods(false);
  }

  loadFoods(forceRefresh = false): void {
    this.isLoading.set(true);
    this.errorMessage.set('');

    this.foodApiService.getAllFoods(forceRefresh).subscribe({
      next: (data) => {
        const sorted = [...data].sort((a, b) => a.name.localeCompare(b.name));
        this.foods.set(sorted);
        this.isLoading.set(false);
      },
      error: (err) => {
        this.isLoading.set(false);
        this.errorMessage.set(
          extractErrorMessage(err, 'Failed to load food catalog.')
        );
      },
    });
  }

  onSearchInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.searchQuery.set(input.value);
  }

  openCreateForm(): void {
    if (!this.permissionService.canCreateFood()) {
      return;
    }
    this.clearMessages();
    this.confirmDeleteId.set(null);
    this.editingFoodId.set(null);
    this.foodForm.reset({
      name: '',
      calories: null,
      protein: 0,
      carbohydrates: 0,
      fat: 0,
      fiber: 0,
    });
    this.isFormOpen.set(true);
  }

  openEditForm(food: FoodItem): void {
    if (!this.permissionService.canUpdateFood()) {
      return;
    }
    this.clearMessages();
    this.confirmDeleteId.set(null);
    this.editingFoodId.set(food.id);
    this.foodForm.reset({
      name: food.name,
      calories: food.calories,
      protein: food.protein,
      carbohydrates: food.carbohydrates,
      fat: food.fat,
      fiber: food.fiber ?? 0,
    });
    this.isFormOpen.set(true);
  }

  closeForm(): void {
    this.isFormOpen.set(false);
    this.editingFoodId.set(null);
    this.foodForm.reset();
  }

  estimatedCalories(): number {
    const { protein, carbohydrates, fat } = this.foodForm.getRawValue();
    const p = Number(protein) || 0;
    const c = Number(carbohydrates) || 0;
    const f = Number(fat) || 0;
    return Math.round(p * 4 + c * 4 + f * 9);
  }

  submitForm(): void {
    if (this.foodForm.invalid || this.isSaving()) {
      this.foodForm.markAllAsTouched();
      return;
    }

    const raw = this.foodForm.getRawValue();
    const payload: FoodUpsertPayload = {
      name: (raw.name ?? '').trim(),
      calories: raw.calories === null || raw.calories === undefined ? null : Number(raw.calories),
      protein: Number(raw.protein ?? 0),
      carbohydrates: Number(raw.carbohydrates ?? 0),
      fat: Number(raw.fat ?? 0),
      fiber: raw.fiber === null || raw.fiber === undefined ? 0 : Number(raw.fiber),
    };

    const editingId = this.editingFoodId();
    this.clearMessages();
    this.isSaving.set(true);

    const request$ = editingId
      ? this.foodApiService.updateFood(editingId, payload)
      : this.foodApiService.createFood(payload);

    request$.subscribe({
      next: (savedFood) => {
        this.isSaving.set(false);
        this.foods.update((current) => {
          const next = editingId
            ? current.map((item) => (item.id === editingId ? savedFood : item))
            : [...current, savedFood];
          return next.sort((a, b) => a.name.localeCompare(b.name));
        });
        this.successMessage.set(
          editingId
            ? `Updated "${savedFood.name}".`
            : `Created "${savedFood.name}".`
        );
        this.closeForm();
      },
      error: (err) => {
        this.isSaving.set(false);
        this.errorMessage.set(
          extractErrorMessage(
            err,
            editingId
              ? 'Failed to update food item.'
              : 'Failed to create food item.'
          )
        );
      },
    });
  }

  requestDelete(id: string): void {
    if (!this.permissionService.canDeleteFood()) {
      return;
    }
    this.confirmDeleteId.set(id);
  }

  cancelDelete(): void {
    this.confirmDeleteId.set(null);
  }

  confirmDelete(food: FoodItem): void {
    if (!this.permissionService.canDeleteFood() || this.deletingId()) {
      return;
    }

    this.clearMessages();
    this.deletingId.set(food.id);

    this.foodApiService.deleteFood(food.id).subscribe({
      next: () => {
        this.deletingId.set(null);
        this.confirmDeleteId.set(null);
        this.foods.update((current) => current.filter((item) => item.id !== food.id));
        if (this.editingFoodId() === food.id) {
          this.closeForm();
        }
        this.successMessage.set(`Deleted "${food.name}".`);
      },
      error: (err) => {
        this.deletingId.set(null);
        this.confirmDeleteId.set(null);
        this.errorMessage.set(
          extractErrorMessage(err, `Failed to delete "${food.name}".`)
        );
      },
    });
  }

  clearMessages(): void {
    this.errorMessage.set('');
    this.successMessage.set('');
  }
}