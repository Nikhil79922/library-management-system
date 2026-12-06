package com.nikkssy.library_management.dto.notifications;

import lombok.*;

import java.util.Map;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationRequest {
    private Map<String, Object> variables;
}