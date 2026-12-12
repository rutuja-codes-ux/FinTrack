package com.fintrack.service;

import com.fintrack.domain.entity.Category;
import com.fintrack.domain.entity.User;
import com.fintrack.domain.enums.CategoryType;
import com.fintrack.dto.category.CategoryRequest;
import com.fintrack.dto.category.CategoryResponse;
import com.fintrack.exception.ConflictException;
import com.fintrack.exception.ResourceNotFoundException;
import com.fintrack.mapper.CategoryMapper;
import com.fintrack.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final UserService userService;
    private final CategoryMapper categoryMapper;

    @Transactional(readOnly = true)
    public List<CategoryResponse> list(UUID userId, CategoryType type) {
        List<Category> categories = type == null
            ? categoryRepository.findByUserIdOrderByTypeAscNameAsc(userId)
            : categoryRepository.findByUserIdAndTypeOrderByNameAsc(userId, type);
        return categories.stream().map(categoryMapper::toResponse).toList();
    }

    @Transactional
    public CategoryResponse create(UUID userId, CategoryRequest request) {
        String trimmedName = request.name().trim();
        if (categoryRepository.existsByUserIdAndNameIgnoreCaseAndType(userId, trimmedName, request.type())) {
            throw new ConflictException("A category with this name and type already exists");
        }
        User user = userService.getUserOrThrow(userId);
        Category category = Category.builder()
            .user(user)
            .name(trimmedName)
            .type(request.type())
            .icon(request.icon().trim())
            .color(request.color().trim())
            .isDefault(false)
            .build();
        return categoryMapper.toResponse(categoryRepository.save(category));
    }

    @Transactional
    public CategoryResponse update(UUID userId, UUID categoryId, CategoryRequest request) {
        Category category = getOwnedCategoryOrThrow(userId, categoryId);
        String trimmedName = request.name().trim();
        categoryRepository.findByUserIdAndNameIgnoreCaseAndType(userId, trimmedName, request.type())
            .filter(other -> !other.getId().equals(categoryId))
            .ifPresent(other -> {
                throw new ConflictException("A category with this name and type already exists");
            });

        category.setName(trimmedName);
        category.setType(request.type());
        category.setIcon(request.icon().trim());
        category.setColor(request.color().trim());
        return categoryMapper.toResponse(categoryRepository.save(category));
    }

    @Transactional
    public void delete(UUID userId, UUID categoryId) {
        Category category = getOwnedCategoryOrThrow(userId, categoryId);
        categoryRepository.delete(category);
    }

    @Transactional(readOnly = true)
    public Category getOwnedCategoryOrThrow(UUID userId, UUID categoryId) {
        return categoryRepository.findByIdAndUserId(categoryId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
    }
}
