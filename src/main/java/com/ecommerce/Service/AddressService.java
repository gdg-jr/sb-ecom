package com.ecommerce.Service;

import com.ecommerce.Model.Address;
import com.ecommerce.Model.User;
import com.ecommerce.Payload.AddressDTO;
import com.ecommerce.Payload.AddressResponse;

import java.util.List;

public interface AddressService {
    AddressDTO addAddress(AddressDTO addressDTO, User user);

    List<AddressDTO> getAllAddresses();

    AddressDTO getAddressById(Long addressId);

    List<AddressDTO> getUserAddresses(User user);

    AddressDTO updateAddress(Long addressId, AddressDTO addressDTO);

    String deleteAddressById(Long addressId);
}
