package com.ecommerce.Service;

import com.ecommerce.Exception.APIException;
import com.ecommerce.Exception.ResourceNotFoundException;
import com.ecommerce.Model.Cart;
import com.ecommerce.Model.CartItem;
import com.ecommerce.Model.Product;
import com.ecommerce.Payload.CartDTO;
import com.ecommerce.Payload.ProductDTO;
import com.ecommerce.Repository.CartItemRepository;
import com.ecommerce.Repository.CartRepository;
import com.ecommerce.Repository.ProductRepository;
import com.ecommerce.Security.jwt.AuthUtil;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Stream;

@Service
public class CartServiceImpl implements CartService {

    @Autowired
    private CartRepository cartRepository;
    @Autowired
    private AuthUtil authUtil;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private CartItemRepository cartItemRepository;
    @Autowired
    private ModelMapper modelMapper;

    @Override
    public CartDTO addProductToCart(Long productId, Integer quantity) {
        ///Find existing cart or create one
        Cart cart = createCart();
        ///Retrieve Product Details
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "ProductId", productId));
        ///Perform validations
        CartItem cartItem = cartItemRepository.findCartItemByProductAndCartId(cart.getCartId(),productId);
        if(cartItem != null){
            throw new APIException("Product " + product.getProductName() + " already exists");
        }
        if (product.getQuantity() == 0) {
            throw new APIException(product.getProductName() + "is not available");
        }
        if (product.getQuantity() < quantity) {
            throw new APIException(product.getProductName() + "is not available as much requested. We only have" + product.getQuantity());
        }
        ///Create Cart item
        CartItem  newCartItem = new CartItem();
        newCartItem.setProduct(product);
        newCartItem.setCart(cart);
        newCartItem.setQuantity(quantity);
        newCartItem.setDiscount(product.getDiscount());
        newCartItem.setProductPrice(product.getSpecialPrice());
        ///Save Cart item
        cartItemRepository.save(newCartItem);
        if (!cart.getCartItems().contains(newCartItem)) {
            cart.getCartItems().add(newCartItem);
        }
        product.setQuantity(product.getQuantity());
        cart.setTotalPrice(cart.getTotalPrice() + product.getSpecialPrice()*quantity);
        cartRepository.save(cart);
        ///Return the updated Cart information
        CartDTO cartDTO = modelMapper.map(cart,CartDTO.class);
        ///This next line, before the product is set to the CartDTO is required so that the quality can be mapped in the cartitem from the cart.
        List<CartItem> cartItems = cart.getCartItems();
        Stream<ProductDTO> productDTOStream = cartItems.stream().map(item ->{
            ProductDTO map = modelMapper.map(item.getProduct(),ProductDTO.class);
            map.setQuantity(item.getQuantity());
            return map;
        });
        cartDTO.setProducts(productDTOStream.toList());
        return cartDTO;
    }

    /*@Override
    public List<CartDTO> getAllCarts() {
        List<Cart> carts = cartRepository.findAll();
        if (carts.isEmpty()) {
            throw new APIException("No carts found");
        }
        List<CartDTO> cartDTOs = carts.stream()
                .map(cart ->{
                    CartDTO cartDTO = modelMapper.map(cart,CartDTO.class);
                    ///This line takes the specific quantity of the product that is picked in the cart.
                    cart.getCartItems().forEach((c -> c.getProduct().setQuantity(c.getQuantity())));
                    ///this is needs as the cart has it as product and cartDTO needs to have productDTO
                    List<ProductDTO> productDTOs = cart.getCartItems().stream()
                            .map(p-> modelMapper.map(p.getProduct(),ProductDTO.class))
                            .toList();
                    cartDTO.setProducts(productDTOs);
                    return cartDTO;
                }).toList();
        return cartDTOs;
    }

    @Override
    public CartDTO getCart(String emailId, Long cartId) {
        Cart cart = cartRepository.findCartByEmailAndCartId(emailId,cartId);
        if (cart == null) {
            throw new ResourceNotFoundException("Cart", "CartId", cartId);
        }
        CartDTO cartDTO = modelMapper.map(cart,CartDTO.class);

        ///This line takes the specific quantity of the product that is picked in the cart.
        cart.getCartItems().forEach((c -> c.getProduct().setQuantity(c.getQuantity())));

        List<ProductDTO> products = cart.getCartItems().stream()
                .map(p-> modelMapper.map(p.getProduct(),ProductDTO.class)).toList();
        cartDTO.setProducts(products);
        return cartDTO;
    }*/

    @Override
    public List<CartDTO> getAllCarts() {
        List<Cart> carts = cartRepository.findAll();
        if (carts.isEmpty()) {
            throw new APIException("No carts found");
        }
        ///Reuse one mapping method so every endpoint builds the cart response the same way
        return carts.stream().map(this::toCartDTO).toList();
    }

    @Override
    public CartDTO getCart(String emailId, Long cartId) {
        Cart cart = cartRepository.findCartByEmailAndCartId(emailId, cartId);
        if (cart == null) {
            throw new ResourceNotFoundException("Cart", "CartId", cartId);
        }
        ///An empty cart still exists (the cart row is kept for good), so tell the user it has no items.
        ///This returns an error response with this message instead of the empty cart
        if (cart.getCartItems().isEmpty()) {
            throw new APIException("Your cart is empty");
        }
        return toCartDTO(cart);
    }

    ///Converts a Cart into a CartDTO, showing the quantity in the cart (not the product stock)
    private CartDTO toCartDTO(Cart cart) {
        CartDTO cartDTO = modelMapper.map(cart, CartDTO.class);
        List<ProductDTO> products = cart.getCartItems().stream().map(item -> {
            ProductDTO dto = modelMapper.map(item.getProduct(), ProductDTO.class);
            ///Set the cart quantity on the DTO only, never on the Product entity
            dto.setQuantity(item.getQuantity());
            return dto;
        }).toList();
        cartDTO.setProducts(products);
        return cartDTO;
    }


    @Override
    ///Rolls back everything if any step fails part-way through the update
    @Transactional
    public CartDTO updateProductQuantityInCart(Long productId, Integer quantity) {

        ///Get the cart of the logged-in user (cart comes from the session email)
        Cart cart = cartRepository.findCartByEmail(authUtil.loggedInEmail());
        if (cart == null) {
            throw new APIException("Cart not found for the logged-in user");
        }

        ///Get the product from the id passed in the API
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "ProductId", productId));

        ///Check that the product is actually in this user's cart
        CartItem cartItem = cartItemRepository.findCartItemByProductAndCartId(cart.getCartId(), productId);
        if (cartItem == null) {
            throw new APIException("Product " + product.getProductName() + " does not exist in the cart");
        }

        ///Calculate the new quantity (quantity is +1 for add, -1 for delete)
        int newQuantity = cartItem.getQuantity() + quantity;

        ///Prevent negative quantities
        if (newQuantity < 0) {
            throw new APIException("The resulting quantity cannot be negative");
        }

        ///Stock is only checked when increasing, so an out-of-stock item can still be decreased or removed
        if (quantity > 0 && product.getQuantity() < newQuantity) {
            throw new APIException(product.getProductName()
                    + " is not available as much requested. We only have " + product.getQuantity());
        }

        ///Update the cart total using the price stored on the cart item (the price when it was added)
        cart.setTotalPrice(cart.getTotalPrice() + cartItem.getProductPrice() * quantity);

        if (newQuantity == 0) {
            ///Quantity reached 0: remove the item from the cart's list first so it is not returned in the response
            cart.getCartItems().remove(cartItem);
            ///Then delete the cart item from the database
            cartItemRepository.delete(cartItem);
        } else {
            ///Otherwise just save the new quantity
            cartItem.setQuantity(newQuantity);
            cartItemRepository.save(cartItem);
        }
        ///Save the updated cart total
        cartRepository.save(cart);

        ///Build the response
        CartDTO cartDTO = modelMapper.map(cart, CartDTO.class);

        ///The product list is built from the cart items so we can return the CartItem quantity,
        ///not the total stock quantity of the product
        List<ProductDTO> products = cart.getCartItems().stream().map(item -> {
            ProductDTO dto = modelMapper.map(item.getProduct(), ProductDTO.class);
            ///Replace the stock quantity with the quantity in the cart
            dto.setQuantity(item.getQuantity());
            return dto;
        }).toList();
        cartDTO.setProducts(products);
        return cartDTO;
    }

    /*@Override
    public String deleteProductFromCart(Long cartId, Long productId) {
        Cart cart = cartRepository.findById(cartId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart", "CartId", cartId));

        CartItem cartItem = cartItemRepository.findCartItemByProductAndCartId(cartId,productId);
        if (cartItem == null) {
            throw new ResourceNotFoundException("Product", "productId", productId);
        }

        cart.setTotalPrice(cart.getTotalPrice() - (cartItem.getProductPrice() * cartItem.getQuantity()));
        cartItemRepository.deleteCartItemByProductIdAndCartId(cartId,productId);

        return "Product" + cartItem.getProduct().getProductName() + " is removed";
    }*/

    @Override
    ///Rolls back everything if any step fails part-way through the delete
    @Transactional
    public String deleteProductFromCart(Long cartId, Long productId) {

        ///Find the cart from the id passed in the API
        Cart cart = cartRepository.findById(cartId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart", "CartId", cartId));

        ///Only allow the owner of the cart to delete from it
        if (!cart.getUser().getEmail().equals(authUtil.loggedInEmail())) {
            throw new APIException("You can only remove products from your own cart");
        }

        ///Check that the product is actually in this cart
        CartItem cartItem = cartItemRepository.findCartItemByProductAndCartId(cartId, productId);
        if (cartItem == null) {
            throw new ResourceNotFoundException("Product", "productId", productId);
        }

        ///Reduce the cart total using the price stored on the cart item
        cart.setTotalPrice(cart.getTotalPrice() - (cartItem.getProductPrice() * cartItem.getQuantity()));

        ///Save the new total first, so it is written before the delete query runs
        cartRepository.save(cart);

        ///Delete the cart item using the repository query
        cartItemRepository.deleteCartItemByProductIdAndCartId(cartId, productId);

        return "Product " + cartItem.getProduct().getProductName() + " is removed from the cart";
    }


    private Cart createCart(){
        Cart userCart = cartRepository.findCartByEmail(authUtil.loggedInEmail());
        if (userCart!=null) {
            return userCart;
        }
        Cart cart = new Cart();
        cart.setTotalPrice(0.00);
        cart.setUser(authUtil.loggedInUser());
        Cart newCart = cartRepository.save(cart);
        return newCart;
    }

    @Override
    public void updateProductInCart(Long cartId, Long productId) {
        Cart cart = cartRepository.findCartByEmail(authUtil.loggedInEmail());
        if (cart == null) {
            throw new APIException("Cart not found for the logged-in user");
        }

        ///Get the product from the id passed in the API
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "ProductId", productId));

        CartItem cartItem = cartItemRepository.findCartItemByProductAndCartId(cartId, productId);
        if (cartItem == null) {
            throw new APIException("Product " + product.getProductName() + " does not exist in the cart");
        }
        ///From the total price in the cart, omitting the old product price {1000 - 100*2 = 800}
        double cartPrice = cart.getTotalPrice() - (cartItem.getProductPrice() * cartItem.getQuantity());
        ///Setting the new product price per unit {200}
        cartItem.setProductPrice(product.getSpecialPrice());
        /// Adding the new product price in total which is determined by the quantity that we have. { 800 + 200*2 = 1200}
        cart.setTotalPrice(cartPrice +  cartItem.getProductPrice() * cartItem.getQuantity());
        cartItem =  cartItemRepository.save(cartItem);
        //cartRepository.save(cart);
    }
}
