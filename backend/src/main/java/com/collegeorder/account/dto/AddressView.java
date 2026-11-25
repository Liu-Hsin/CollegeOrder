package com.collegeorder.account.dto;

import com.collegeorder.account.UserAddress;

public record AddressView(
        Long id,
        String contactName,
        String contactPhone,
        String area,
        String building,
        String room,
        String fullAddress,
        boolean defaultAddress) {

    public static AddressView from(UserAddress address) {
        return new AddressView(
                address.getId(),
                address.getContactName(),
                address.getContactPhone(),
                address.getArea(),
                address.getBuilding(),
                address.getRoom(),
                address.fullAddress(),
                address.isDefaultAddress());
    }
}
