package com.github.yakupovdev.aituawards.controller;

import com.github.yakupovdev.aituawards.model.dto.ErrorResponseDto;
import com.github.yakupovdev.aituawards.model.dto.applicantprofile.request.UpdateApplicantProfileRequestDto;
import com.github.yakupovdev.aituawards.model.dto.applicantprofile.response.GetApplicantProfileResponseDto;
import com.github.yakupovdev.aituawards.security.principal.AppPrincipal;
import com.github.yakupovdev.aituawards.service.ApplicantProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.Set;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@Tag(name = "Applicant profiles", description = "Applicant profile editing and administrative read access")
@SecurityRequirement(name = "sessionCookie")
public class ApplicantProfileController {

    private final ApplicantProfileService profiles;
    private final ApplicantProfileRequestReader requestReader;

    @GetMapping("/me/profile")
    @Operation(summary = "Get your applicant profile", description = """
            Available to active users with any role. If the profile has never been saved, returns the account name
            and email with empty collections and a null last save time. This read does not create a profile.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current or initial profile"),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Access denied",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    public ResponseEntity<GetApplicantProfileResponseDto> getMyProfile(
            @Parameter(hidden = true) @AuthenticationPrincipal AppPrincipal principal) {
        return ResponseEntity.ok(profiles.getProfile(principal.getUserId()));
    }

    @PutMapping(path = "/me/profile", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Save your applicant profile", description = """
            Available to active users with any role. Requires a CSRF token. Omitted fields retain their values.
            Explicit null clears a field, and an empty array clears a collection. An empty object makes no changes.
            The first save starts from the account name and email. Dates use YYYY-MM-DD.
            """, requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
            content = @Content(schema = @Schema(implementation = UpdateApplicantProfileRequestDto.class))))
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Saved or unchanged profile"),
            @ApiResponse(responseCode = "400", description = "Malformed body or invalid profile fields",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Access denied or invalid CSRF token",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "415", description = "The body must use application/json",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "500", description = "The profile could not be saved",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    public ResponseEntity<GetApplicantProfileResponseDto> updateMyProfile(
            @Parameter(hidden = true) @AuthenticationPrincipal AppPrincipal principal,
            @RequestBody JsonNode body) {
        var request = requestReader.read(body);
        return ResponseEntity.ok(profiles.updateProfile(principal.getUserId(), request, Set.copyOf(body.propertyNames())));
    }

    @GetMapping("/users/{id}/profile")
    @Operation(summary = "Get a user's applicant profile", description = """
            Requires an active global ADMIN. Blocked users' profiles are available.
            If the user has never saved a profile, returns the initial representation populated from the account.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current or initial profile"),
            @ApiResponse(responseCode = "400", description = "Invalid user UUID",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Access denied",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "404", description = "User does not exist or has been deleted",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    public ResponseEntity<GetApplicantProfileResponseDto> getUserProfile(
            @Parameter(description = "User UUID") @PathVariable UUID id) {
        return ResponseEntity.ok(profiles.getProfile(id));
    }
}
