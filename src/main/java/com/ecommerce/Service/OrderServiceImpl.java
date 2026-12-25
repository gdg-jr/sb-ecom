package com.ecommerce.Service;

import com.ecommerce.Exception.APIException;
import com.ecommerce.Exception.ResourceNotFoundException;
import com.ecommerce.Model.*;
import com.ecommerce.Payload.OrderDTO;
import com.ecommerce.Payload.OrderItemDTO;
import com.ecommerce.Repository.*;
import jakarta.transaction.Transactional;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class OrderServiceImpl implements OrderService {
    @Autowired
    private CartRepository cartRepository;
    @Autowired
    private AddressRepository addressRepository;
    @Autowired
    private PaymentRepository paymentRepository;
    @Autowired
    private OrderRepository orderRepository;
    @Autowired
    private OrderItemRepository orderItemRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private CartService cartService;
    @Autowired
    private CartItemRepository cartItemRepository;
    @Autowired
    private ModelMapper modelMapper;

    /*@Override
    @Transactional
    public OrderDTO placeOrder(String emailId, Long addressId, String paymentMethod, String pgName, String pgPaymentId, String pgStatus, String pgResponseMessage) {
        ///Getting User Cart
        Cart cart = cartRepository.findCartByEmail(emailId);
        if(cart==null){
            throw new ResourceNotFoundException("Cart","email",emailId);
        }
        Address address = addressRepository.findById(addressId)
                .orElseThrow(() -> new ResourceNotFoundException("Address","id",addressId));

        ///Create a new order with payment info
        Order order = new Order();
        order.setEmail(emailId);
        order.setOrderDate(LocalDate.now());
        order.setTotalAmount(cart.getTotalPrice());
        order.setAddress(address);
        order.setOrderStatus("order Accepted!");

        Payment payment = new Payment(paymentMethod,pgPaymentId,pgStatus,pgResponseMessage,pgName);
        payment.setOrder(order);
        payment = paymentRepository.save(payment);
        order.setPayment(payment);

        Order savedOrder = orderRepository.save(order);
        ///Get items from the cart into the order items
        List<CartItem> cartItems = cart.getCartItems();
        if(cartItems.isEmpty()){
            throw new APIException("Cart is empty!");
        }
        List<OrderItem> orderItems = new ArrayList<>();
        for (CartItem cartItem : cartItems) {
            OrderItem orderItem = new OrderItem();
            orderItem.setProduct(cartItem.getProduct());
            orderItem.setQuantity(cartItem.getQuantity());
            orderItem.setDiscount(cartItem.getDiscount());
            orderItem.setOrderedProductPrice(cartItem.getProductPrice());
            orderItem.setOrder(order);
            orderItems.add(orderItem);
        }
        orderItems = orderItemRepository.saveAll(orderItems);

        ///Update product stock
        cart.getCartItems().forEach(item -> {
            int  quantity = item.getQuantity();
            Product product = item.getProduct();
            product.setQuantity(product.getQuantity()-quantity);
            productRepository.save(product);
            ///Clear the cart
            cartService.deleteProductFromCart(cart.getCartId(),item.getProduct().getProductId());
        });

        ///Send back order summary
        OrderDTO orderDTO = modelMapper.map(savedOrder,OrderDTO.class);
        orderItems.forEach(orderItem -> orderDTO.getOrderItems().add(modelMapper.map(orderItem, OrderItemDTO.class)));
        orderDTO.setAddressId(addressId);

        return orderDTO;
    }*/

    @Override
///Rolls back the order, payment and stock changes if anything fails part-way through
    @Transactional
    public OrderDTO placeOrder(String emailId, Long addressId, String paymentMethod, String pgName,
                               String pgPaymentId, String pgStatus, String pgResponseMessage) {

        ///Getting User Cart.
        ///A user whose last cart was removed after an order has no cart row, so treat it as empty.
        ///Check BEFORE creating anything, so an empty cart never touches the database
        Cart cart = cartRepository.findCartByEmail(emailId);
        if (cart == null || cart.getCartItems().isEmpty()) {
            throw new APIException("Cart is empty!");
        }
        List<CartItem> cartItems = cart.getCartItems();

        ///Check stock for every item up front, so we never reduce stock for an order that will fail
        for (CartItem cartItem : cartItems) {
            Product product = cartItem.getProduct();
            if (product.getQuantity() < cartItem.getQuantity()) {
                throw new APIException("Not enough stock for " + product.getProductName()
                        + ". We only have " + product.getQuantity());
            }
        }

        Address address = addressRepository.findById(addressId)
                .orElseThrow(() -> new ResourceNotFoundException("Address", "id", addressId));

        ///Create a new order with payment info
        Order order = new Order();
        order.setEmail(emailId);
        order.setOrderDate(LocalDate.now());
        order.setTotalAmount(cart.getTotalPrice());
        order.setAddress(address);
        order.setOrderStatus("order Accepted!");

        Payment payment = new Payment(paymentMethod, pgPaymentId, pgStatus, pgResponseMessage, pgName);
        payment.setOrder(order);
        payment = paymentRepository.save(payment);
        order.setPayment(payment);

        Order savedOrder = orderRepository.save(order);

        ///Copy the cart items into order items, and reduce the stock in the same loop.
        ///The loop only READS the cart list; nothing is removed from it here
        List<OrderItem> orderItems = new ArrayList<>();
        for (CartItem cartItem : cartItems) {
            OrderItem orderItem = new OrderItem();
            orderItem.setProduct(cartItem.getProduct());
            orderItem.setQuantity(cartItem.getQuantity());
            orderItem.setDiscount(cartItem.getDiscount());
            orderItem.setOrderedProductPrice(cartItem.getProductPrice());
            orderItem.setOrder(savedOrder);
            orderItems.add(orderItem);

            ///Update product stock
            Product product = cartItem.getProduct();
            product.setQuantity(product.getQuantity() - cartItem.getQuantity());
            productRepository.save(product);
        }
        orderItems = orderItemRepository.saveAll(orderItems);

        ///Delete the cart items first (they point at the cart), then the cart itself.
        ///Both use direct delete queries, so Hibernate's cascades cannot bring the rows back
        List<CartItem> itemsToRemove = new ArrayList<>(cart.getCartItems());
        for (CartItem item : itemsToRemove) {
            cartItemRepository.deleteCartItemByProductIdAndCartId(
                    cart.getCartId(), item.getProduct().getProductId());
        }
        cartRepository.deleteCartById(cart.getCartId());

        ///Do NOT call cartRepository.save(cart) or cart.setTotalPrice(...) after this:
        ///the row no longer exists, and saving it would fail

        ///Send back order summary
        OrderDTO orderDTO = modelMapper.map(savedOrder, OrderDTO.class);

        ///Build the list of order item DTOs ourselves and set it on the DTO.
        ///ModelMapper copies Product.quantity (stock left) into the product inside each item,
        ///so overwrite it on the DTO with the quantity actually ordered. The entity is not touched
        List<OrderItemDTO> orderItemDTOs = orderItems.stream()
                .map(orderItem -> {
                    OrderItemDTO itemDTO = modelMapper.map(orderItem, OrderItemDTO.class);
                    itemDTO.getProduct().setQuantity(orderItem.getQuantity());
                    return itemDTO;
                })
                .collect(Collectors.toList());
        orderDTO.setOrderItems(orderItemDTOs);
        orderDTO.setAddressId(addressId);

        return orderDTO;
    }
}
