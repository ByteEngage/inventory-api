package com.inventory.dto;
import lombok.*;
import java.util.Set;

@Data @NoArgsConstructor @AllArgsConstructor @Builder
public class AuthResponse {
    private String token;
    private String type;
    private String username;
    private String email;
    private Set<String> roles;
    private long expiresIn;
}
