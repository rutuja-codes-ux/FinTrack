package com.fintrack.mapper;

import com.fintrack.domain.entity.Category;
import com.fintrack.dto.category.CategoryResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface CategoryMapper {
    @Mapping(target = "isDefault", source = "default")
    CategoryResponse toResponse(Category category);
}
