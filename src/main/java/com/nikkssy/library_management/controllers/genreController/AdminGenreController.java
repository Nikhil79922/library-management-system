package com.nikkssy.library_management.controllers.genreController;

import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.dto.genre.GenreRequest;
import com.nikkssy.library_management.dto.genre.GenreResponse;
import com.nikkssy.library_management.services.impl.GenreServicesImpl;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/admin/genres")
@RequiredArgsConstructor
public class AdminGenreController {

    private final GenreServicesImpl genreService;

    // Create genre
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

    // Update genre
    @PutMapping("/{id}")
    public ResponseEntity<SuccessResponse<GenreResponse>> updateGenre(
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

    // Soft delete genre
    @DeleteMapping("/{id}")
    public ResponseEntity<SuccessResponse<Void>> deleteGenre(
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

    // Permanently delete genre
    @DeleteMapping("/{id}/hard")
    public ResponseEntity<SuccessResponse<Void>> hardDeleteGenre(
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
