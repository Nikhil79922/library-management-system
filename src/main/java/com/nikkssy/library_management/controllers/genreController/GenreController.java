
package com.nikkssy.library_management.controllers.genreController;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.dto.genre.GenreResponse;
import com.nikkssy.library_management.services.impl.GenreServicesImpl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.Parameter;

import lombok.RequiredArgsConstructor;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/genres")
@RequiredArgsConstructor
@Tag(
        name = "Genre Management",
        description = "APIs for retrieving, searching and counting book genres"
)
@SecurityRequirement(name = "bearerAuth")
public class GenreController {

    private final GenreServicesImpl genreService;


    // =========================================
    // GET ALL GENRES
    // =========================================

    @Operation(
            summary = "Get all genres",
            description = "Retrieves all genres with pagination, sorted by display order in ascending order by default."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Genres retrieved successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    @GetMapping
    public ResponseEntity<SuccessResponse<PageResponse<GenreResponse>>> getAllGenres(

            @ParameterObject
            @PageableDefault(
                    size = 10,
                    sort = "displayOrder",
                    direction = Sort.Direction.ASC
            )
            Pageable pageable) {

        PageResponse<GenreResponse> resData = genreService.getAllGenres(pageable);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Genres retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // GET GENRE BY ID
    // =========================================

    @Operation(
            summary = "Get genre by ID",
            description = "Retrieves genre details using its unique database ID."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Genre retrieved successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "404", description = "Genre not found")
    })
    @GetMapping("/{id}")
    public ResponseEntity<SuccessResponse<GenreResponse>> getGenreById(

            @Parameter(description = "Unique ID of the genre", example = "1")
            @PathVariable Long id) {

        GenreResponse resData = genreService.getGenreById(id);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Genre retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // GET ACTIVE GENRES WITH SUBGENRES
    // =========================================

    @Operation(
            summary = "Get active genres with subgenres",
            description = "Retrieves active genres along with their associated subgenres using pagination."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Active genres retrieved successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    @GetMapping("/active")
    public ResponseEntity<SuccessResponse<PageResponse<GenreResponse>>>
    getAllActiveGenresWithSubGenres(

            @ParameterObject
            @PageableDefault(
                    sort = "displayOrder",
                    direction = Sort.Direction.ASC
            )
            Pageable pageable
    ) {

        PageResponse<GenreResponse> resData =
                genreService.getAllActiveGenresWithSubGenres(pageable);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Active genres retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // GET TOP ORDERED GENRES
    // =========================================

    @Operation(
            summary = "Get top ordered genres",
            description = "Retrieves genres ordered by displayOrder in ascending order, with pagination."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Top ordered genres retrieved successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    @GetMapping("/top-order")
    public ResponseEntity<SuccessResponse<PageResponse<GenreResponse>>>
    getTopOrderGenres(

            @ParameterObject
            @PageableDefault(
                    sort = "displayOrder",
                    direction = Sort.Direction.ASC
            )
            Pageable pageable
    ) {

        PageResponse<GenreResponse> resData = genreService.getTopOrderGenres(pageable);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Top ordered genres retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // SEARCH GENRES
    // =========================================

    @Operation(
            summary = "Search genres",
            description = "Searches genres using a search term and supports pagination."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Genre search completed successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid search parameters"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    @GetMapping("/search")
    public ResponseEntity<SuccessResponse<PageResponse<GenreResponse>>> searchGenres(

            @Parameter(
                    description = "Search term used to find matching genres",
                    example = "Science"
            )
            @RequestParam String searchTerm,

            @ParameterObject
            @PageableDefault(size = 10)
            Pageable pageable) {

        PageResponse<GenreResponse> resData =
                genreService.searchGenres(searchTerm, pageable);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Genres search completed successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // COUNT ACTIVE GENRES
    // =========================================

    @Operation(
            summary = "Get total active genres",
            description = "Returns the total number of currently active genres."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Active genre count retrieved successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    @GetMapping("/count/active")
    public ResponseEntity<SuccessResponse<Long>> getTotalActiveGenres() {

        long resData = genreService.getTotalActiveGenres();

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Active genre count retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }
}
