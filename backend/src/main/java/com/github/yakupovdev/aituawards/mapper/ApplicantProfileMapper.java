package com.github.yakupovdev.aituawards.mapper;

import com.github.yakupovdev.aituawards.model.dto.applicantprofile.AwardDto;
import com.github.yakupovdev.aituawards.model.dto.applicantprofile.EducationDto;
import com.github.yakupovdev.aituawards.model.dto.applicantprofile.response.GetApplicantProfileResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.UserProfileDefaultsDto;
import com.github.yakupovdev.aituawards.model.entity.ApplicantProfile;
import org.mapstruct.BeanMapping;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.Named;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, imports = List.class)
public interface ApplicantProfileMapper {

    @Mapping(target = "positionCode", source = "position.code")
    @Mapping(target = "updatedAt", source = "profile", qualifiedByName = "lastSavedAt")
    GetApplicantProfileResponseDto toGetApplicantProfileResponseDto(ApplicantProfile profile,
                                                                    @Context ObjectMapper json);

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "fullName", source = "displayName")
    @Mapping(target = "corporateEmail", source = "email")
    @Mapping(target = "education", expression = "java(List.of())")
    @Mapping(target = "taughtDisciplines", expression = "java(List.of())")
    @Mapping(target = "awards", expression = "java(List.of())")
    GetApplicantProfileResponseDto toEmptyProfile(UserProfileDefaultsDto defaults);

    @Named("lastSavedAt")
    default Instant lastSavedAt(ApplicantProfile profile) {
        return profile.getUpdatedAt() == null ? profile.getCreatedAt() : profile.getUpdatedAt();
    }

    default List<EducationDto> toEducation(JsonNode value, @Context ObjectMapper json) {
        return toList(value, json, new TypeReference<List<EducationDto>>() {});
    }

    default List<String> toTaughtDisciplines(JsonNode value, @Context ObjectMapper json) {
        return toList(value, json, new TypeReference<List<String>>() {});
    }

    default List<AwardDto> toAwards(JsonNode value, @Context ObjectMapper json) {
        return toList(value, json, new TypeReference<List<AwardDto>>() {});
    }

    default JsonNode toJsonArray(List<?> items, ObjectMapper json) {
        return items.isEmpty() ? null : json.valueToTree(items);
    }

    private static <T> List<T> toList(JsonNode value, ObjectMapper json, TypeReference<List<T>> type) {
        return value == null || value.isNull() ? List.of() : json.convertValue(value, type);
    }
}
