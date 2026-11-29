
package com.nikkssy.library_management.controllers.bookController;

import com.nikkssy.library_management.dto.book.BookResponse;
import com.nikkssy.library_management.dto.book.BookSearchSpecification;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.services.impl.BookServicesImpl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.Parameter;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/books")
@RequiredArgsConstructor
@Validated
@Tag(
        name = "Book Management",
        description = "Public APIs for retrieving, searching and counting books"
)
public class BookController {

    private final BookServicesImpl bookService;


    // =========================================
    // GET BOOK BY ID
    // =========================================

    @Operation(
            summary = "Get book by ID",
            description = "Retrieves the details of an active book using its unique database ID."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Book retrieved successfully"),
            @ApiResponse(responseCode = "404", description = "Book not found")
    })
    @GetMapping("/{id}")
    public ResponseEntity<SuccessResponse<BookResponse>> getBookById(
            @Parameter(description = "Unique ID of the book", example = "1")
            @PathVariable Long id) {

        BookResponse resData = bookService.getBookById(id);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Book retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // GET BOOK BY ISBN
    // =========================================

    @Operation(
            summary = "Get book by ISBN",
            description = "Retrieves book details using its ISBN-10 or ISBN-13 identifier."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Book retrieved successfully"),
            @ApiResponse(responseCode = "404", description = "Book not found")
    })
    @GetMapping("/isbn/{isbn}")
    public ResponseEntity<SuccessResponse<BookResponse>> getBookByISBN(
            @Parameter(
                    description = "ISBN-10 or ISBN-13 of the book",
                    example = "9780132350884"
            )
            @PathVariable String isbn) {

        BookResponse resData = bookService.getBookByISBN(isbn);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Book retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // COUNT ACTIVE BOOKS
    // =========================================

    @Operation(
            summary = "Get total active books",
            description = "Returns the total number of active book records."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Active book count retrieved successfully")
    })
    @GetMapping("/count/active")
    public ResponseEntity<SuccessResponse<Long>> getTotalActiveBooks() {

        long resData = bookService.getTotalActiveBooks();

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Active book count retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // COUNT AVAILABLE BOOK COPIES
    // =========================================

    @Operation(
            summary = "Get total available book copies",
            description = "Returns the total number of currently available book copies."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Available book copies count retrieved successfully")
    })
    @GetMapping("/count/available")
    public ResponseEntity<SuccessResponse<Long>> getTotalAvailableBooks() {

        long resData = bookService.getTotalAvailableBooks();

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Available book copies count retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }


    // =========================================
    // SEARCH BOOKS
    // =========================================

    @Operation(
            summary = "Search books",
            description = "Searches books using available filters with pagination and sorting. Default page size is 10, sorted by title in ascending order."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Books search completed successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid search filters or pagination parameters")
    })
    @GetMapping("/search")
    public ResponseEntity<SuccessResponse<PageResponse<BookResponse>>>
    searchBookWithFilters(

            @Valid
            @ParameterObject
            @ModelAttribute BookSearchSpecification filter,

            @ParameterObject
            @PageableDefault(
                    size = 10,
                    sort = "title",
                    direction = Sort.Direction.ASC
            )
            Pageable pageable) {

        PageResponse<BookResponse> resData =
                bookService.searchBookWithFilters(filter, pageable);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Books search completed successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }
}
