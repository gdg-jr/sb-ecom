package com.ecommerce.Security.jwt;

import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class MessageResonse {
    private String message;

    public MessageResonse(String message) {
        this.message = message;
    }

}
