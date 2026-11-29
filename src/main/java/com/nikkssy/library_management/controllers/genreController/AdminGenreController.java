
package com.nikkssy.library_management.controllers.genreController;

import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.dto.genre.GenreRequest;
import com.nikkssy.library_management.dto.genre.GenreResponse;
import com.nikkssy.library_management.services.impl.GenreServicesImpl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.Parameter;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/admin/genres")
@RequiredArgsConstructor
@Tag(
        name = "Admin - Genre Management",
        description = "Administrative APIs for creating, updating and deleting book genres"
)
@SecurityRequirement(name = "bearerAuth")
public class AdminGenreController {

    private final GenreServicesImpl genreService;


    // =========================================
    // CREATE GENRE
    // =========================================

    @Operation(
            summary = "Create a genre",
            description = "Creates a new book genre using the supplied genre details."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Genre created successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid genre details or validation failure"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @PostMapping
    public ResponseEntity<SuccessResponse<GenreResponse>> createGenre(
            @Valid @RequestBody GenreRequest genreRequest) {

        GenreResponse resData = genreService.createGenre(genreRequest);

        return ResponseEntity.status(HttpStatus.CREATED).body(
                new SuccessResponse<>(
                        true,
                        "Genre created successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.CREATED.value()
                )
        );
    }


    // =========================================
    // UPDATE GENRE
    // =========================================

    @Operation(
            summary = "Update a genre",
            description = "Updates an existing genre using its ID and the supplied genre details."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Genre updated successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid genre details"),
            @ApiResponse(responseCode = "404", description = "Genre not found"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @PutMapping("/{id}")
    public ResponseEntity<SuccessResponse<GenreResponse>> updateGenre(
            @Parameter(description = "ID of the genre to update", example = "1")
            @PathVariable Long id,
            @Valid @RequestBody GenreRequest genreRequest) {

        GenreResponse resData = genreService.updateGenre(id, genreRequest);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Genre updated successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // SOFT DELETE GENRE
    // =========================================

    @Operation(
            summary = "Deactivate a genre",
            description = "Soft-deletes a genre by deactivating it without permanently removing its database record."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Genre deactivated successfully"),
            @ApiResponse(responseCode = "404", description = "Genre not found"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<SuccessResponse<Void>> deleteGenre(
            @Parameter(description = "ID of the genre to deactivate", example = "1")
            @PathVariable Long id) {

        genreService.deleteGenre(id);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Genre deactivated successfully",
                        null,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // HARD DELETE GENRE
    // =========================================

    @Operation(
            summary = "Permanently delete a genre",
            description = "Permanently removes a genre record from the database. This operation is irreversible."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Genre permanently deleted successfully"),
            @ApiResponse(responseCode = "404", description = "Genre not found"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @DeleteMapping("/{id}/hard")
    public ResponseEntity<SuccessResponse<Void>> hardDeleteGenre(
            @Parameter(description = "ID of the genre to permanently delete", example = "1")
            @PathVariable Long id) {

        genreService.hardDeleteGenre(id);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Genre permanently deleted successfully",
                        null,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }
}
