
package com.nikkssy.library_management.controllers.bookController;

import com.nikkssy.library_management.dto.book.BookResponse;
import com.nikkssy.library_management.dto.book.CreateBookRequest;
import com.nikkssy.library_management.dto.book.UpdateBookRequest;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.services.impl.BookServicesImpl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.Parameter;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/admin/books")
@RequiredArgsConstructor
@Validated
@Tag(
        name = "Admin - Book Management",
        description = "Administrative APIs for creating, updating and deleting books"
)
@SecurityRequirement(name = "bearerAuth")
public class AdminBookController {

    private final BookServicesImpl bookService;


    // =========================================
    // CREATE BOOK
    // =========================================

    @Operation(
            summary = "Create a book",
            description = "Creates a new book using the provided book details."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Book created successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid book details or validation failure"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @PostMapping
    public ResponseEntity<SuccessResponse<BookResponse>> createBook(
            @Valid @RequestBody CreateBookRequest request) {

        BookResponse resData = bookService.createBook(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(
                new SuccessResponse<>(
                        true,
                        "Book created successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.CREATED.value()
                )
        );
    }


    // =========================================
    // BULK CREATE BOOKS
    // =========================================

    @Operation(
            summary = "Create books in bulk",
            description = "Creates multiple books in a single request. The request must contain between 1 and 20 valid books."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Books created successfully"),
            @ApiResponse(responseCode = "400", description = "Empty list, validation failure or invalid book details"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @PostMapping("/bulk")
    public ResponseEntity<SuccessResponse<List<BookResponse>>> createBooksInBulk(
            @RequestBody
            @NotEmpty(message = "Book list cannot be empty")
            @Size(max = 20, message = "You can create a maximum of 100 books at a time")
            List<@Valid CreateBookRequest> requests) {

        List<BookResponse> resData =
                bookService.createBooksInBulk(requests);

        return ResponseEntity.status(HttpStatus.CREATED).body(
                new SuccessResponse<>(
                        true,
                        "Books created successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.CREATED.value()
                )
        );
    }


    // =========================================
    // UPDATE BOOK
    // =========================================

    @Operation(
            summary = "Update a book",
            description = "Partially updates an existing book using its ID and the supplied fields."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Book updated successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid update details"),
            @ApiResponse(responseCode = "404", description = "Book not found"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @PatchMapping("/{id}")
    public ResponseEntity<SuccessResponse<BookResponse>> updateBookById(
            @Parameter(description = "ID of the book to update", example = "1")
            @PathVariable Long id,
            @Valid @RequestBody UpdateBookRequest request) {

        BookResponse resData =
                bookService.updateBookById(id, request);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Book updated successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // SOFT DELETE BOOK
    // =========================================

    @Operation(
            summary = "Deactivate a book",
            description = "Soft-deletes a book by deactivating it without permanently removing its database record."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Book deactivated successfully"),
            @ApiResponse(responseCode = "404", description = "Book not found"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<SuccessResponse<Void>> softDeleteBookById(
            @Parameter(description = "ID of the book to deactivate", example = "1")
            @PathVariable Long id) {

        bookService.softDeleteBookById(id);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Book deactivated successfully",
                        null,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // HARD DELETE BOOK
    // =========================================

    @Operation(
            summary = "Permanently delete a book",
            description = "Permanently removes a book record from the database. This operation is irreversible."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Book permanently deleted successfully"),
            @ApiResponse(responseCode = "404", description = "Book not found"),
            @ApiResponse(responseCode = "403", description = "Administrator access required")
    })
    @DeleteMapping("/{id}/hard")
    public ResponseEntity<SuccessResponse<Void>> hardDeleteBookById(
            @Parameter(description = "ID of the book to permanently delete", example = "1")
            @PathVariable Long id) {

        bookService.hardDeleteBookById(id);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Book permanently deleted successfully",
                        null,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }
}
