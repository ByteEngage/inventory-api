package com.inventory.dto;
import lombok.*;
import java.time.LocalDateTime;
import java.util.Map;

@Data @NoArgsConstructor @AllArgsConstructor @Builder
public class AIChatResponse {
    private String answer;
    private String model;
    private LocalDateTime timestamp;
    private Map<String, Object> contextUsed;
}
