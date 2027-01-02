package com.github.yakupovdev.aituawards.controller;

import com.github.yakupovdev.aituawards.model.dto.ErrorResponseDto;
import com.github.yakupovdev.aituawards.model.dto.competition.response.GetCompetitionResponseDto;
import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationResponseDto;
import com.github.yakupovdev.aituawards.service.CompetitionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/competitions")
@RequiredArgsConstructor
@Tag(name = "Competitions", description = "Published competitions and nominations")
@SecurityRequirement(name = "sessionCookie")
public class CompetitionController {

    private final CompetitionService competitionService;

    @GetMapping("/current")
    @Operation(summary = "Get the current competition", description = """
            Available to active users with any role. Returns the latest published competition with open submissions
            (start inclusive, end exclusive), or the latest published competition if none has open submissions.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current competition and its stages"),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Access denied",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "404", description = "No published competition exists",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    public ResponseEntity<GetCompetitionResponseDto> getCurrentCompetition() {
        return ResponseEntity.ok(competitionService.getCurrentCompetition());
    }

    @GetMapping("/{id}/nominations")
    @Operation(summary = "List a competition's nominations", description = """
            Available to active users with any role. Returns active nominations and their eligibility rules
            for a published competition.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Nominations and eligibility rules"),
            @ApiResponse(responseCode = "400", description = "Invalid competition UUID",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Access denied",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "404", description = "Published competition not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    public ResponseEntity<List<GetNominationResponseDto>> getNominations(
            @Parameter(description = "Competition UUID") @PathVariable UUID id) {
        return ResponseEntity.ok(competitionService.getPublishedNominations(id));
    }
}
