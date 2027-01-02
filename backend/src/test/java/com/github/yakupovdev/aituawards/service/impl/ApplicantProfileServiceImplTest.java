package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.FieldValidationException;
import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.mapper.ApplicantProfileMapperImpl;
import com.github.yakupovdev.aituawards.model.dto.applicantprofile.request.UpdateApplicantProfileRequestDto;
import com.github.yakupovdev.aituawards.model.dto.audit.AuditEvent;
import com.github.yakupovdev.aituawards.model.dto.user.UserProfileDefaultsDto;
import com.github.yakupovdev.aituawards.model.entity.ApplicantProfile;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.AuditAction;
import com.github.yakupovdev.aituawards.model.enums.AuditEntityType;
import com.github.yakupovdev.aituawards.repository.ApplicantProfileRepository;
import com.github.yakupovdev.aituawards.service.AuditLogService;
import com.github.yakupovdev.aituawards.service.DictionaryService;
import com.github.yakupovdev.aituawards.service.UserService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ApplicantProfileServiceImplTest {

    private static final UserProfileDefaultsDto DEFAULTS = new UserProfileDefaultsDto("Account Name", "login@example.com");
    private final UUID userId = UUID.randomUUID();
    private final JsonMapper json = JsonMapper.builder().build();

    @Mock
    private ApplicantProfileRepository repository;

    @Mock
    private UserService users;

    @Mock
    private DictionaryService dictionaries;

    @Mock
    private AuditLogService audit;

    @Mock
    private EntityManager entityManager;

    private ApplicantProfileServiceImpl profiles;

    @BeforeEach
    void createService() {
        profiles = new ApplicantProfileServiceImpl(
                repository, users, dictionaries, audit, new ApplicantProfileMapperImpl(), entityManager, json);
    }

    @Test
    void readsDefaultsAndTreatsAnEmptyPutAsARead() {
        when(users.getProfileDefaults(userId)).thenReturn(DEFAULTS);
        when(repository.findByUserId(userId)).thenReturn(Optional.empty());

        var profile = profiles.getProfile(userId);
        assertEquals(DEFAULTS.displayName(), profile.fullName());
        assertEquals(DEFAULTS.email(), profile.corporateEmail());
        assertEquals(List.of(), profile.education());
        assertEquals(List.of(), profile.taughtDisciplines());
        assertEquals(List.of(), profile.awards());
        assertNull(profile.updatedAt());
        assertEquals(profile, profiles.updateProfile(userId, request("{}"), Set.of()));
        verify(users, never()).getProfileDefaultsForUpdate(userId);
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(audit, entityManager);
    }

    @Test
    void propagatesNotFoundBeforeExposingProfileData() {
        when(users.getProfileDefaults(userId)).thenThrow(new NotFoundException("User not found"));

        assertThrows(NotFoundException.class, () -> profiles.getProfile(userId));
        verifyNoInteractions(repository, audit);
    }

    @Test
    void createsProfileWithDefaultsOnlyForOmittedFieldsAndAuditsSafeValues() {
        var user = new User();
        when(users.getProfileDefaultsForUpdate(userId)).thenReturn(DEFAULTS);
        when(entityManager.getReference(User.class, userId)).thenReturn(user);
        when(repository.saveAndFlush(any(ApplicantProfile.class))).thenAnswer(call -> call.getArgument(0));

        var result = profiles.updateProfile(userId, request("""
                {"fullName":null,"phone":"+77010000000","department":"Engineering"}
                """), Set.of("fullName", "phone", "department"));

        assertNull(result.fullName());
        assertEquals(DEFAULTS.email(), result.corporateEmail());
        assertEquals("+77010000000", result.phone());
        var saved = ArgumentCaptor.forClass(ApplicantProfile.class);
        verify(repository).saveAndFlush(saved.capture());
        assertSame(user, saved.getValue().getUser());
        verify(entityManager).refresh(saved.getValue());

        var event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(audit).record(eq(userId), event.capture());
        assertEquals(AuditAction.APPLICANT_PROFILE_CREATED, event.getValue().action());
        assertEquals(AuditEntityType.APPLICANT_PROFILE, event.getValue().entityType());
        assertNull(event.getValue().competitionId());
        assertNull(event.getValue().oldValue());
        assertEquals(Map.of("department", "Engineering",
                "changedFields", List.of("corporateEmail", "phone", "department")), event.getValue().newValue());
    }

    @Test
    void skipsPersistenceAndAuditWhenExistingValuesHaveNotChanged() {
        var profile = new ApplicantProfile();
        profile.setDepartment("Engineering");
        profile.setEducation(json.readTree("[]"));
        when(users.getProfileDefaultsForUpdate(userId)).thenReturn(DEFAULTS);
        when(repository.findByUserId(userId)).thenReturn(Optional.of(profile));

        var result = profiles.updateProfile(userId, request("""
                {"department":"Engineering","education":null}
                """), Set.of("department", "education"));

        assertNull(result.fullName());
        assertNull(result.corporateEmail());
        assertEquals("Engineering", result.department());
        assertEquals(List.of(), result.education());
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(audit, entityManager);
    }

    @Test
    void reportsUnknownPositionBeforeApplyingOtherChanges() {
        var profile = new ApplicantProfile();
        profile.setDepartment("Engineering");
        when(users.getProfileDefaultsForUpdate(userId)).thenReturn(DEFAULTS);
        when(repository.findByUserId(userId)).thenReturn(Optional.of(profile));
        when(dictionaries.findActivePositionIdByCode("UNKNOWN")).thenReturn(Optional.empty());

        var failure = assertThrows(FieldValidationException.class, () -> profiles.updateProfile(userId, request("""
                {"positionCode":"UNKNOWN","department":"New department"}
                """), Set.of("positionCode", "department")));

        assertEquals(Map.of("positionCode", "Position does not exist"), failure.getFieldErrors());
        assertEquals("Engineering", profile.getDepartment());
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(audit, entityManager);
    }

    private UpdateApplicantProfileRequestDto request(String body) {
        return json.readValue(body, UpdateApplicantProfileRequestDto.class);
    }
}
