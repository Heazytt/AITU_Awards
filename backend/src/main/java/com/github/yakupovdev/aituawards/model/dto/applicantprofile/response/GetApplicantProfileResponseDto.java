package com.github.yakupovdev.aituawards.model.dto.applicantprofile.response;

import com.github.yakupovdev.aituawards.model.dto.applicantprofile.AwardDto;
import com.github.yakupovdev.aituawards.model.dto.applicantprofile.EducationDto;
import com.github.yakupovdev.aituawards.model.enums.EmploymentType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record GetApplicantProfileResponseDto(
        String fullName,
        LocalDate birthDate,
        String phone,
        String corporateEmail,
        String department,
        String positionCode,
        LocalDate positionAppointedAt,
        EmploymentType employmentType,
        LocalDate aituTenureStartedAt,
        List<EducationDto> education,
        String academicDegree,
        String academicTitle,
        List<String> taughtDisciplines,
        List<AwardDto> awards,
        @Schema(description = "Time of the last save. Null when the user has no saved profile.")
        Instant updatedAt
) {
}
