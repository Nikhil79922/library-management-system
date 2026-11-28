package com.nikkssy.library_management.controllers.bookController;

import com.nikkssy.library_management.dto.book.BookResponse;
import com.nikkssy.library_management.dto.book.CreateBookRequest;
import com.nikkssy.library_management.dto.book.UpdateBookRequest;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.services.impl.BookServicesImpl;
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
public class AdminBookController {

    private final BookServicesImpl bookService;

    // Create book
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

    // Create books in bulk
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

    // Update book
    @PatchMapping("/{id}")
    public ResponseEntity<SuccessResponse<BookResponse>> updateBookById(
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

    // Soft delete book
    @DeleteMapping("/{id}")
    public ResponseEntity<SuccessResponse<Void>> softDeleteBookById(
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

    // Permanently delete book
    @DeleteMapping("/{id}/hard")
    public ResponseEntity<SuccessResponse<Void>> hardDeleteBookById(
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
