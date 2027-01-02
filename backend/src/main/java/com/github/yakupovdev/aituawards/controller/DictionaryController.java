package com.github.yakupovdev.aituawards.controller;

import com.github.yakupovdev.aituawards.model.dto.ErrorResponseDto;
import com.github.yakupovdev.aituawards.model.dto.dictionary.DictionaryDto;
import com.github.yakupovdev.aituawards.model.enums.DictionaryType;
import com.github.yakupovdev.aituawards.service.DictionaryService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@Tag(name = "Dictionaries", description = "Read-only reference data")
@SecurityRequirement(name = "sessionCookie")
public class DictionaryController {

    private final DictionaryService dictionaries;

    @GetMapping("/dictionaries")
    @Operation(summary = "List active dictionary entries", description = """
            Available to active users with any role. Returns the requested dictionary entries ordered by sortOrder,
            code, and ID. An empty dictionary returns an empty array.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Active dictionary entries"),
            @ApiResponse(responseCode = "400", description = "Missing or invalid dictionary type",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Access denied",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    public ResponseEntity<List<DictionaryDto>> getDictionary(
            @Parameter(description = "Dictionary type", example = "POSITION") @RequestParam DictionaryType type) {
        return ResponseEntity.ok(dictionaries.getActiveEntries(type));
    }
}
