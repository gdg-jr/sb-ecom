package com.ecommerce.Service;

import com.ecommerce.Exception.APIException;
import com.ecommerce.Exception.ResourceNotFoundException;
import com.ecommerce.Model.Address;
import com.ecommerce.Model.User;
import com.ecommerce.Payload.AddressDTO;
import com.ecommerce.Payload.AddressResponse;
import com.ecommerce.Repository.AddressRepository;
import com.ecommerce.Security.jwt.AuthUtil;
import jakarta.transaction.Transactional;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class AddressServiceImpl implements AddressService {


    @Autowired
    private AuthUtil authUtil;
    @Autowired
    private AddressRepository addressRepository;
    @Autowired
    private ModelMapper modelMapper;


    @Override
    public AddressDTO addAddress(AddressDTO addressDTO, User user) {
        Address address = modelMapper.map(addressDTO,Address.class);
        ///Update in User
        List<Address> addressList = user.getAddresses();
        addressList.add(address);
        user.setAddresses(addressList);

        address.setUser(user);
        Address savedAddress = addressRepository.save(address);

        return modelMapper.map(savedAddress, AddressDTO.class);
    }

    @Override
    public List<AddressDTO> getAllAddresses() {
        List<Address> addressList = addressRepository.findAll();
        if(addressList.isEmpty()){
            throw new APIException("No address found");
        }
        ///Convert each Address entity into an AddressDTO so the entity itself is never returned from the API
        List<AddressDTO> addressDTOs = addressList.stream()
                .map(address -> modelMapper.map(address, AddressDTO.class))
                .toList();
        return addressDTOs;
    }

    @Override
    public AddressDTO getAddressById(Long addressId) {
        ///Find the address, or throw a "not found" error if it doesn't exist
        Address address = addressRepository.findById(addressId)
                .orElseThrow(() -> new ResourceNotFoundException("Address", "addressId", addressId));

        ///Convert the Address entity into an AddressDTO before returning it
        return modelMapper.map(address, AddressDTO.class);
    }

    @Override
    public List<AddressDTO> getUserAddresses(User user) {
        ///The user is passed in from the controller; addresses are loaded with it (fetch = EAGER)
        List<Address> addresses = user.getAddresses();

        ///If the user has no address yet, send a clear message back instead of an empty list
        if (addresses == null || addresses.isEmpty()) {
            throw new APIException("No address is present for user " + user.getUserName());
        }
        ///Convert each Address entity into an AddressDTO so the entity is never returned from the API
        return addresses.stream()
                .map(address -> modelMapper.map(address, AddressDTO.class))
                .toList();
    }

    @Override
///Rolls back the update if anything fails part-way through
    @Transactional
    public AddressDTO updateAddress(Long addressId, AddressDTO addressDTO) {

        ///Find the address, or throw a "not found" error if it doesn't exist
        Address address = addressRepository.findById(addressId)
                .orElseThrow(() -> new ResourceNotFoundException("Address", "addressId", addressId));

        ///Copy the new values field by field. We do not use modelMapper here, because it could
        ///overwrite the id or the linked user with null
        address.setStreet(addressDTO.getStreet());
        address.setBuildingName(addressDTO.getBuildingName());
        address.setCity(addressDTO.getCity());
        address.setState(addressDTO.getState());
        address.setCountry(addressDTO.getCountry());
        address.setPincode(addressDTO.getPincode());

        ///Save the changes and convert the result into an AddressDTO
        Address updatedAddress = addressRepository.save(address);
        return modelMapper.map(updatedAddress, AddressDTO.class);
    }

    @Override
///Rolls back the delete if anything fails part-way through
    @Transactional
    public String deleteAddressById(Long addressId) {

        ///Find the address, or throw a "not found" error if it doesn't exist
        Address address = addressRepository.findById(addressId)
                .orElseThrow(() -> new ResourceNotFoundException("Address", "addressId", addressId));

        ///Remove the address from the user's list first. The user's addresses are loaded together with the user
        ///(EAGER) and use cascade, so deleting only the address could bring it back when the session is flushed
        User user = address.getUser();
        if (user != null) {
            user.getAddresses().remove(address);
        }

        ///Now delete the address from the database
        addressRepository.delete(address);

        return "Address with addressId " + addressId + " is deleted";
    }


}