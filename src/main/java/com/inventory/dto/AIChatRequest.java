package com.inventory.dto;
import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class AIChatRequest {
    @NotBlank private String question;
    private boolean includeInventoryContext;
}
