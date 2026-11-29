package com.ecommerce.Security.jwt;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.*;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
public class UserInfoResponse {
    private Long id;
    @JsonIgnore
    private String jwtToken;
    private String userName;
    private List<String> roles;

    /// needed when switiching from token to cookie. In that case, AllArgsConstrutor is not needed.
    public UserInfoResponse(Long id, String userName, List<String> roles) {
        this.id = id;
        this.userName = userName;
        this.roles = roles;
    }
}
