package com.ecommerce.Repository;

import com.ecommerce.Model.Cart;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CartRepository extends JpaRepository<Cart,Long> {

    @Query("SELECT c FROM Cart c where c.user.email = ?1")
    Cart findCartByEmail(String email);

    @Query("SELECT c FROM Cart c where c.user.email = ?1 AND c.id = ?2")
    Cart findCartByEmailAndCartId(String emailId, Long cartId);

    @Query ("SELECT c FROM Cart c JOIN FETCH c.cartItems ci JOIN FETCH ci.product p where p.id = ?1")
    List<Cart> findCartsByProductId(Long productId);

    ///Deletes the cart row straight in SQL. This avoids the User -> Cart cascade bringing it back at flush
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM Cart c WHERE c.cartId = ?1")
    void deleteCartById(Long cartId);
}
