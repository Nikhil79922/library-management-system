package com.nikkssy.library_management.controllers.bookController;

import com.nikkssy.library_management.dto.book.BookResponse;
import com.nikkssy.library_management.dto.book.BookSearchSpecification;
import com.nikkssy.library_management.dto.book.CreateBookRequest;
import com.nikkssy.library_management.dto.book.UpdateBookRequest;
import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.services.impl.BookServicesImpl;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/books")
@RequiredArgsConstructor
@Validated
public class BookController {

    private final BookServicesImpl bookService;

    // Get book by ID
    @GetMapping("/{id}")
    public ResponseEntity<SuccessResponse<BookResponse>> getBookById(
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

    // Get book by ISBN
    @GetMapping("/isbn/{isbn}")
    public ResponseEntity<SuccessResponse<BookResponse>> getBookByISBN(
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

    // Get total active books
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

    // Get total available copies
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


    // Search books with filters, pagination and sorting
    @GetMapping("/search")
    public ResponseEntity<SuccessResponse<PageResponse<BookResponse>>>
    searchBookWithFilters(
            @Valid @ModelAttribute BookSearchSpecification filter,
            @PageableDefault(
                    size = 10,
                    sort = "title",
                    direction = Sort.Direction.ASC
            ) Pageable pageable) {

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
