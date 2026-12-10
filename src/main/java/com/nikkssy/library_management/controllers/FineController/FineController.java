package com.nikkssy.library_management.controllers.FineController;

import com.nikkssy.library_management.dto.commonRes.PageResponse;
import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.dto.fine.response.FineResponse;
import com.nikkssy.library_management.dto.fine.response.FineSummaryResponse;
import com.nikkssy.library_management.entity.enums.FineStatus;
import com.nikkssy.library_management.services.impl.FineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/fines")
@RequiredArgsConstructor
public class FineController {

    private final FineService fineService;

    @Operation(summary = "Get my fines",
            description = "Returns your fines. Pending fines block new checkouts and renewals.")
    @GetMapping("/me")
    public ResponseEntity<SuccessResponse<PageResponse<FineResponse>>> getMyFines(
            @RequestParam(required = false) FineStatus status,
            @ParameterObject
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {

        return ResponseEntity.ok(new SuccessResponse<>(
                true, "Fines retrieved successfully",
                fineService.getMyFines(status, pageable),
                LocalDateTime.now(), HttpStatus.OK.value()));
    }

    @Operation(
            summary = "Get my fine summary",
            description = "Returns the total and count of your PENDING fines, "
                    + "and whether they currently block you from checkout and renewal."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fine summary retrieved successfully")
    })
    @GetMapping("/me/summary")
    public ResponseEntity<SuccessResponse<FineSummaryResponse>> getMyFineSummary() {

        FineSummaryResponse resData = fineService.getMyFineSummary();

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Fine summary retrieved successfully",
                        resData,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }
}