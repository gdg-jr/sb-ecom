package com.ecommerce.Service;

import com.ecommerce.Payload.CartDTO;
import org.springframework.stereotype.Service;


public interface CartService {
    CartDTO addProductToCart(Long productId, Integer quantity);
}
