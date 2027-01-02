package com.github.yakupovdev.aituawards.model.dto.applicantprofile.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;
import com.github.yakupovdev.aituawards.model.dto.applicantprofile.AwardDto;
import com.github.yakupovdev.aituawards.model.dto.applicantprofile.EducationDto;
import com.github.yakupovdev.aituawards.model.enums.EmploymentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "Editable profile fields. An omitted field is preserved. Null clears a field, and an empty array clears a collection.")
public record UpdateApplicantProfileRequestDto(
        @Size(max = 255, message = "Full name must be at most 255 characters")
        String fullName,

        @JsonFormat(shape = JsonFormat.Shape.STRING, lenient = OptBoolean.FALSE)
        @Past(message = "Birth date must be in the past")
        LocalDate birthDate,

        @Schema(example = "+77010000000")
        @Pattern(regexp = "\\+[1-9][0-9]{1,14}", message = "Phone must be in E.164 format")
        String phone,

        @Email(message = "Corporate email must be a valid email address")
        @Size(min = 1, max = 320, message = "Corporate email must be between 1 and 320 characters")
        String corporateEmail,

        @Size(max = 255, message = "Department must be at most 255 characters")
        String department,

        @Schema(description = "Code of an active position from the POSITION dictionary", example = "SENIOR_LECTURER")
        String positionCode,

        @JsonFormat(shape = JsonFormat.Shape.STRING, lenient = OptBoolean.FALSE)
        @PastOrPresent(message = "Position appointment date must be today or in the past")
        LocalDate positionAppointedAt,

        EmploymentType employmentType,

        @JsonFormat(shape = JsonFormat.Shape.STRING, lenient = OptBoolean.FALSE)
        @PastOrPresent(message = "AITU tenure start date must be today or in the past")
        LocalDate aituTenureStartedAt,

        List<@NotNull(message = "Education entry must be an object") @Valid EducationDto> education,

        @Size(max = 255, message = "Academic degree must be at most 255 characters")
        String academicDegree,

        @Size(max = 255, message = "Academic title must be at most 255 characters")
        String academicTitle,

        List<@NotNull(message = "Taught discipline must be a string") String> taughtDisciplines,

        List<@NotNull(message = "Award entry must be an object") @Valid AwardDto> awards
) {
}
