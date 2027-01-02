package com.github.yakupovdev.aituawards.controller;

import com.github.yakupovdev.aituawards.model.dto.ErrorResponseDto;
import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationCriteriaResponseDto;
import com.github.yakupovdev.aituawards.service.NominationService;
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

import java.util.UUID;

@RestController
@RequestMapping("/nominations")
@RequiredArgsConstructor
@Tag(name = "Nominations", description = "Published nomination criteria")
@SecurityRequirement(name = "sessionCookie")
public class NominationController {

    private final NominationService nominationService;

    @GetMapping("/{id}/criteria")
    @Operation(summary = "Get a nomination's criteria tree", description = """
            Available to active users with any role. Returns the criteria from the highest published rule set version
            available now. Ancestors needed to preserve the tree have applicable=false unless directly linked to the
            nomination. A nomination without applicable criteria has an empty blocks list.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rule set metadata and criteria tree"),
            @ApiResponse(responseCode = "400", description = "Invalid nomination UUID",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Access denied",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "404", description = "Published nomination or rule set not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    public ResponseEntity<GetNominationCriteriaResponseDto> getCriteria(
            @Parameter(description = "Nomination UUID") @PathVariable UUID id) {
        return ResponseEntity.ok(nominationService.getPublishedCriteria(id));
    }
}
