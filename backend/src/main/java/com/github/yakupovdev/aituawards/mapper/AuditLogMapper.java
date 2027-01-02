package com.github.yakupovdev.aituawards.mapper;

import com.github.yakupovdev.aituawards.model.dto.audit.response.AuditActorDto;
import com.github.yakupovdev.aituawards.model.dto.audit.response.GetAuditLogResponseDto;
import com.github.yakupovdev.aituawards.model.entity.AuditLog;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface AuditLogMapper {

    @Mapping(target = "actor", source = "entry")
    @Mapping(target = "competitionId", source = "competition.id")
    GetAuditLogResponseDto toGetAuditLogResponseDto(AuditLog entry);

    default AuditActorDto toAuditActorDto(AuditLog entry) {
        return entry.getActorUser() == null ? null
                : new AuditActorDto(entry.getActorUser().getId(), entry.getActorName());
    }
}
