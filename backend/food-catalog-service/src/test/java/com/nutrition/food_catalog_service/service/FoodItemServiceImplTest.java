package com.nutrition.food_catalog_service.service;

import com.nutrition.food_catalog_service.dto.FoodItemCreateDTO;
import com.nutrition.food_catalog_service.dto.FoodItemDTO;
import com.nutrition.food_catalog_service.dto.FoodItemUpdateDTO;
import com.nutrition.food_catalog_service.entity.FoodItem;
import com.nutrition.food_catalog_service.enums.MacroCategory;
import com.nutrition.food_catalog_service.exception.BusinessException;
import com.nutrition.food_catalog_service.exception.ResourceNotFoundException;
import com.nutrition.food_catalog_service.mapper.FoodItemMapper;
import com.nutrition.food_catalog_service.repository.IFoodItemRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FoodItemServiceImplTest {

    @Mock
    private IFoodItemRepository foodItemRepository;

    @Mock
    private FoodItemMapper foodItemMapper;

    @InjectMocks
    private FoodItemServiceImpl foodItemService;

    @Test
    void createFoodItemThrowsWhenDuplicateNameExists() {
        FoodItemCreateDTO dto = FoodItemCreateDTO.builder()
                .name("Chicken Breast")
                .protein(31.0).carbohydrates(0.0).fat(3.6)
                .build();
        when(foodItemRepository.existsByNameIgnoreCase("Chicken Breast")).thenReturn(true);

        assertThrows(BusinessException.class, () -> foodItemService.createFoodItem(dto));
        verify(foodItemRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void createFoodItemSavesAndReturnsDtoWhenUnique() {
        UUID id = UUID.randomUUID();
        FoodItemCreateDTO dto = FoodItemCreateDTO.builder()
                .name("Chicken Breast")
                .protein(31.0).carbohydrates(0.0).fat(3.6).fiber(0.0)
                .build();
        FoodItem entity = FoodItem.builder().name("Chicken Breast").build();
        FoodItem saved = FoodItem.builder().id(id).name("Chicken Breast").dominantMacro(MacroCategory.PROTEIN).build();
        FoodItemDTO expected = FoodItemDTO.builder().id(id).name("Chicken Breast").dominantMacro(MacroCategory.PROTEIN).build();

        when(foodItemRepository.existsByNameIgnoreCase("Chicken Breast")).thenReturn(false);
        when(foodItemMapper.toEntity(dto)).thenReturn(entity);
        when(foodItemRepository.save(entity)).thenReturn(saved);
        when(foodItemMapper.toDTO(saved)).thenReturn(expected);

        FoodItemDTO actual = foodItemService.createFoodItem(dto);

        assertEquals(expected, actual);
        verify(foodItemRepository).save(entity);
    }

    @Test
    void updateFoodItemThrowsWhenNameBelongsToAnotherItem() {
        UUID targetId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        FoodItem target = FoodItem.builder().id(targetId).name("Oats").build();
        FoodItem other = FoodItem.builder().id(otherId).name("Rice").build();
        FoodItemUpdateDTO dto = FoodItemUpdateDTO.builder()
                .name("Rice").protein(8.0).carbohydrates(78.0).fat(0.9)
                .build();

        when(foodItemRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(foodItemRepository.findByNameIgnoreCase("Rice")).thenReturn(Optional.of(other));

        assertThrows(BusinessException.class, () -> foodItemService.updateFoodItem(targetId, dto));
        verify(foodItemRepository, never()).save(target);
    }

    @Test
    void updateFoodItemAllowsKeepingSameNameOnSameItem() {
        UUID id = UUID.randomUUID();
        FoodItem existing = FoodItem.builder().id(id).name("Oats").build();
        FoodItemUpdateDTO dto = FoodItemUpdateDTO.builder()
                .name("Oats").protein(13.5).carbohydrates(68.0).fat(7.0).fiber(10.0)
                .build();
        FoodItemDTO expected = FoodItemDTO.builder().id(id).name("Oats").build();

        when(foodItemRepository.findById(id)).thenReturn(Optional.of(existing));
        when(foodItemRepository.findByNameIgnoreCase("Oats")).thenReturn(Optional.of(existing));
        when(foodItemRepository.save(existing)).thenReturn(existing);
        when(foodItemMapper.toDTO(existing)).thenReturn(expected);

        FoodItemDTO actual = foodItemService.updateFoodItem(id, dto);

        assertEquals(expected, actual);
        verify(foodItemMapper).updateEntityFromDTO(dto, existing);
        verify(foodItemRepository).save(existing);
    }

    @Test
    void deleteFoodItemThrowsWhenNotFound() {
        UUID id = UUID.randomUUID();
        when(foodItemRepository.existsById(id)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> foodItemService.deleteFoodItem(id));
        verify(foodItemRepository, never()).deleteById(id);
    }

    @Test
    void searchFoodItemsReturnsAllWhenQueryIsBlankAndTrimsOtherwise() {
        FoodItem item = FoodItem.builder().id(UUID.randomUUID()).name("Chicken Breast").build();
        FoodItemDTO dto = FoodItemDTO.builder().id(item.getId()).name("Chicken Breast").build();

        when(foodItemRepository.findAll()).thenReturn(List.of(item));
        when(foodItemRepository.findByNameContainingIgnoreCase("chicken")).thenReturn(List.of(item));
        when(foodItemMapper.toDTO(item)).thenReturn(dto);

        assertEquals(1, foodItemService.searchFoodItemsByName("   ").size());
        assertEquals(1, foodItemService.searchFoodItemsByName("  chicken  ").size());
        verify(foodItemRepository).findByNameContainingIgnoreCase("chicken");
    }
}