package com.nikkssy.library_management.mapper;

import com.nikkssy.library_management.dto.fine.response.FineResponse;
import com.nikkssy.library_management.entity.Fine;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class FineMapper {

    // Entity -> Response DTO
    public FineResponse toResponse(Fine fine) {

        return new FineResponse(
                fine.getId(),
                fine.getUser().getId(),
                fine.getBookLoan().getId(),
                fine.getBookLoan().getBook().getTitle(),
                fine.getType(),
                fine.getAmount(),
                fine.getStatus(),
                fine.getReason(),
                fine.getSettledDate(),
                fine.getSettlementSource(),
                fine.getPayment() != null ? fine.getPayment().getId() : null,
                fine.getCreatedAt()
        );
    }

    // Entity list -> Response DTO list
    public List<FineResponse> toResponseList(List<Fine> fines) {
        return fines.stream()
                .map(this::toResponse)
                .toList();
    }
}