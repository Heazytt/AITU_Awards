package com.github.yakupovdev.aituawards.service;

import com.github.yakupovdev.aituawards.model.dto.applicantprofile.request.UpdateApplicantProfileRequestDto;
import com.github.yakupovdev.aituawards.model.dto.applicantprofile.response.GetApplicantProfileResponseDto;

import java.util.Set;
import java.util.UUID;

public interface ApplicantProfileService {

    GetApplicantProfileResponseDto getProfile(UUID userId);

    GetApplicantProfileResponseDto updateProfile(UUID userId, UpdateApplicantProfileRequestDto request,
                                                 Set<String> presentFields);
}
