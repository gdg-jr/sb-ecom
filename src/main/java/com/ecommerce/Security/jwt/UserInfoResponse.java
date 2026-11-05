package com.ecommerce.Security.jwt;

import lombok.*;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
public class UserInfoResponse {
    private Long id;
    private String jwtToken;
    private String userName;
    private List<String> roles;
}
