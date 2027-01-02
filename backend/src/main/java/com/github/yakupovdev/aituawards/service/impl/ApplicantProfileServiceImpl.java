package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.FieldValidationException;
import com.github.yakupovdev.aituawards.mapper.ApplicantProfileMapper;
import com.github.yakupovdev.aituawards.model.dto.applicantprofile.request.UpdateApplicantProfileRequestDto;
import com.github.yakupovdev.aituawards.model.dto.applicantprofile.response.GetApplicantProfileResponseDto;
import com.github.yakupovdev.aituawards.model.dto.audit.AuditEvent;
import com.github.yakupovdev.aituawards.model.dto.user.UserProfileDefaultsDto;
import com.github.yakupovdev.aituawards.model.entity.ApplicantProfile;
import com.github.yakupovdev.aituawards.model.entity.Dictionary;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.AuditAction;
import com.github.yakupovdev.aituawards.model.enums.AuditEntityType;
import com.github.yakupovdev.aituawards.repository.ApplicantProfileRepository;
import com.github.yakupovdev.aituawards.service.ApplicantProfileService;
import com.github.yakupovdev.aituawards.service.AuditLogService;
import com.github.yakupovdev.aituawards.service.DictionaryService;
import com.github.yakupovdev.aituawards.service.UserService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
public class ApplicantProfileServiceImpl implements ApplicantProfileService {

    private final ApplicantProfileRepository profiles;
    private final UserService users;
    private final DictionaryService dictionaries;
    private final AuditLogService audit;
    private final ApplicantProfileMapper mapper;
    private final EntityManager entityManager;
    private final ObjectMapper json;

    @Override
    @Transactional(readOnly = true)
    public GetApplicantProfileResponseDto getProfile(UUID userId) {
        var defaults = users.getProfileDefaults(userId);
        return profiles.findByUserId(userId)
                .map(profile -> mapper.toGetApplicantProfileResponseDto(profile, json))
                .orElseGet(() -> mapper.toEmptyProfile(defaults));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public GetApplicantProfileResponseDto updateProfile(UUID userId, UpdateApplicantProfileRequestDto request,
                                                        Set<String> presentFields) {
        if (presentFields.isEmpty()) {
            return getProfile(userId);
        }

        var defaults = users.getProfileDefaultsForUpdate(userId);
        var existing = profiles.findByUserId(userId);
        var profile = existing.orElseGet(ApplicantProfile::new);
        var changes = new ProfileChanges(presentFields);
        boolean created = existing.isEmpty();
        if (created) {
            profile.setUser(entityManager.getReference(User.class, userId));
            applyDefaults(profile, defaults, changes);
        }
        applyUpdate(profile, request, changes);

        if (created || !changes.changedFields.isEmpty()) {
            profile = profiles.saveAndFlush(profile);
            // Use the persisted timestamp precision for both the PUT response and subsequent reads.
            entityManager.refresh(profile);
            audit.record(userId, changes.toAuditEvent(profile.getId(), created));
        }
        return mapper.toGetApplicantProfileResponseDto(profile, json);
    }

    private void applyDefaults(ApplicantProfile profile, UserProfileDefaultsDto defaults, ProfileChanges changes) {
        if (!changes.includes("fullName")) {
            changes.change("fullName", null, defaults.displayName(), profile::setFullName);
        }
        if (!changes.includes("corporateEmail")) {
            changes.change("corporateEmail", null, defaults.email(), profile::setCorporateEmail);
        }
    }

    private void applyUpdate(ApplicantProfile profile, UpdateApplicantProfileRequestDto request, ProfileChanges changes) {
        if (changes.includes("positionCode")) {
            updatePosition(profile, request.positionCode(), changes);
        }
        changes.apply("fullName", profile.getFullName(), request.fullName(), profile::setFullName);
        changes.apply("birthDate", profile.getBirthDate(), request.birthDate(), profile::setBirthDate);
        changes.apply("phone", profile.getPhone(), request.phone(), profile::setPhone);
        changes.apply("corporateEmail", profile.getCorporateEmail(), request.corporateEmail(), profile::setCorporateEmail);
        changes.apply("department", profile.getDepartment(), request.department(), profile::setDepartment);
        changes.apply("positionAppointedAt", profile.getPositionAppointedAt(), request.positionAppointedAt(),
                profile::setPositionAppointedAt);
        changes.apply("employmentType", profile.getEmploymentType(), request.employmentType(), profile::setEmploymentType);
        changes.apply("aituTenureStartedAt", profile.getAituTenureStartedAt(), request.aituTenureStartedAt(),
                profile::setAituTenureStartedAt);
        changes.apply("academicDegree", profile.getAcademicDegree(), request.academicDegree(), profile::setAcademicDegree);
        changes.apply("academicTitle", profile.getAcademicTitle(), request.academicTitle(), profile::setAcademicTitle);

        if (changes.includes("education")) {
            changes.change("education", mapper.toEducation(profile.getEducation(), json), emptyIfNull(request.education()),
                    items -> profile.setEducation(mapper.toJsonArray(items, json)));
        }
        if (changes.includes("taughtDisciplines")) {
            changes.change("taughtDisciplines", mapper.toTaughtDisciplines(profile.getTaughtDisciplines(), json),
                    emptyIfNull(request.taughtDisciplines()), items -> profile.setTaughtDisciplines(mapper.toJsonArray(items, json)));
        }
        if (changes.includes("awards")) {
            changes.change("awards", mapper.toAwards(profile.getAwards(), json), emptyIfNull(request.awards()),
                    items -> profile.setAwards(mapper.toJsonArray(items, json)));
        }
    }

    private void updatePosition(ApplicantProfile profile, String code, ProfileChanges changes) {
        UUID positionId = code == null ? null : dictionaries.findActivePositionIdByCode(code)
                .orElseThrow(() -> new FieldValidationException(Map.of("positionCode", "Position does not exist")));
        var currentPosition = profile.getPosition();
        String currentCode = currentPosition == null ? null : currentPosition.getCode();
        changes.change("positionCode", currentCode, code, ignored -> profile.setPosition(
                positionId == null ? null : entityManager.getReference(Dictionary.class, positionId)));
    }

    private static <T> List<T> emptyIfNull(List<T> items) {
        return items == null ? List.of() : items;
    }

    private static final class ProfileChanges {

        private static final Set<String> AUDIT_VALUE_FIELDS = Set.of(
                "department", "positionCode", "positionAppointedAt", "employmentType", "aituTenureStartedAt",
                "education", "academicDegree", "academicTitle", "taughtDisciplines", "awards");

        private final Set<String> presentFields;
        private final List<String> changedFields = new ArrayList<>();
        private final Map<String, Object> oldValues = new LinkedHashMap<>();
        private final Map<String, Object> newValues = new LinkedHashMap<>();

        private ProfileChanges(Set<String> presentFields) {
            this.presentFields = presentFields;
        }

        private boolean includes(String field) {
            return presentFields.contains(field);
        }

        private <T> void apply(String field, T oldValue, T newValue, Consumer<T> setter) {
            if (includes(field)) {
                change(field, oldValue, newValue, setter);
            }
        }

        private <T> void change(String field, T oldValue, T newValue, Consumer<T> setter) {
            if (Objects.equals(oldValue, newValue)) {
                return;
            }
            setter.accept(newValue);
            changedFields.add(field);
            if (AUDIT_VALUE_FIELDS.contains(field)) {
                oldValues.put(field, oldValue);
                newValues.put(field, newValue);
            }
        }

        private AuditEvent toAuditEvent(UUID profileId, boolean created) {
            newValues.put("changedFields", List.copyOf(changedFields));
            return new AuditEvent(created ? AuditAction.APPLICANT_PROFILE_CREATED : AuditAction.APPLICANT_PROFILE_UPDATED,
                    AuditEntityType.APPLICANT_PROFILE, profileId, null, created ? null : oldValues, newValues, null);
        }
    }
}
