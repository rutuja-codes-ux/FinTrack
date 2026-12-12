package com.fintrack.mapper;

import com.fintrack.domain.entity.User;
import com.fintrack.dto.auth.UserProfileResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface UserMapper {
    @Mapping(target = "isGuest", source = "guest")
    UserProfileResponse toProfileResponse(User user);
}
