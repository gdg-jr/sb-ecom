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

    @Override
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
    }


    @Override
    ///For rollback if there is any issue in between during update of the transaction
    @Transactional
    public CartDTO updateProductQuantityInCart(Long productId, Integer quantity) {

        ///Cart taken from session
        String emailId = authUtil.loggedInEmail();
        Cart cartFromSession = cartRepository.findCartByEmail(emailId);
        Long cartId = cartFromSession.getCartId();
        Cart cart = cartRepository.findById(cartId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart", "CartId", cartId));

        /// Get the product from the data passed from the API
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "ProductId", productId));

        ///Perform validations
        CartItem cartItemForValidation = cartItemRepository.findCartItemByProductAndCartId(cart.getCartId(),productId);
        if(cartItemForValidation != null){
            throw new APIException("Product " + product.getProductName() + " already exists");
        }
        if (product.getQuantity() == 0) {
            throw new APIException(product.getProductName() + "is not available");
        }
        if (product.getQuantity() < quantity) {
            throw new APIException(product.getProductName() + "is not available as much requested. We only have" + product.getQuantity());
        }

        ///Now checking if the product is present in the cartItem
        CartItem cartItem = cartItemRepository.findCartItemByProductAndCartId(cartId,productId);
        if (cartItem == null) {
            throw new APIException("Product " + product.getProductName() + " does not exist in the cart");
        }

        /// Updating details in Cart and CartItem
        cartItem.setProductPrice(product.getSpecialPrice());
        cartItem.setQuantity(cartItem.getQuantity() + quantity);
        cartItem.setDiscount(product.getDiscount());
        cart.setTotalPrice(cart.getTotalPrice() + (cartItem.getProduct().getPrice() * quantity));
        ///Saving in Cart and CartItem
        cartRepository.save(cart);
        CartItem updatedCartItem = cartItemRepository.save(cartItem);
        ///Validation check if the count of the product goes down to 0 after all the updates in the above line,
        ///it should be removed from the CartItem.
        if(updatedCartItem.getQuantity()==0)
        {
            cartItemRepository.deleteById(updatedCartItem.getCartItemId());
        }
        CartDTO cartDTO = modelMapper.map(cart,CartDTO.class);
        List<CartItem> cartItems = cart.getCartItems();
        ///Get the updated product list for this cartitem
        Stream<ProductDTO> productStream = cartItems.stream().map(item->{
            ProductDTO map = modelMapper.map(item.getProduct(),ProductDTO.class);
            ///Below line is to udpate the right quantity. Since the above line would bring the total product quantity. Not the CartItem Qty.
            map.setQuantity(item.getQuantity());
            return map;
        });
        cartDTO.setProducts(productStream.toList());
        return cartDTO;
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
}
