package com.collegeorder.account;

import com.collegeorder.account.dto.AddressRequest;
import com.collegeorder.account.dto.AddressView;
import com.collegeorder.common.BizException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 收货地址簿。默认地址全局唯一，设置新的会自动清掉旧的。
 */
@Service
@RequiredArgsConstructor
public class AddressService {

    private static final int MAX_ADDRESSES = 20;

    private final UserAddressRepository addressRepository;

    @Transactional(readOnly = true)
    public List<AddressView> list(Long accountId) {
        return addressRepository.findByAccountIdOrderByDefaultAddressDescIdDesc(accountId).stream()
                .map(AddressView::from)
                .toList();
    }

    @Transactional
    public AddressView create(Long accountId, AddressRequest request) {
        if (addressRepository.countByAccountId(accountId) >= MAX_ADDRESSES) {
            throw BizException.business("地址数量已达上限 " + MAX_ADDRESSES + " 条");
        }
        UserAddress address = new UserAddress();
        address.setAccountId(accountId);
        apply(address, request);

        boolean makeDefault = request.defaultAddress() || addressRepository.countByAccountId(accountId) == 0;
        if (makeDefault) {
            addressRepository.clearDefault(accountId);
            address.setDefaultAddress(true);
        }
        addressRepository.save(address);
        return AddressView.from(address);
    }

    @Transactional
    public AddressView update(Long accountId, Long addressId, AddressRequest request) {
        UserAddress address = requireOwned(accountId, addressId);
        apply(address, request);
        if (request.defaultAddress()) {
            addressRepository.clearDefault(accountId);
            address.setDefaultAddress(true);
        }
        addressRepository.save(address);
        return AddressView.from(address);
    }

    @Transactional
    public void delete(Long accountId, Long addressId) {
        UserAddress address = requireOwned(accountId, addressId);
        addressRepository.delete(address);
    }

    @Transactional
    public AddressView setDefault(Long accountId, Long addressId) {
        UserAddress address = requireOwned(accountId, addressId);
        addressRepository.clearDefault(accountId);
        address.setDefaultAddress(true);
        addressRepository.save(address);
        return AddressView.from(address);
    }

    private UserAddress requireOwned(Long accountId, Long addressId) {
        return addressRepository.findByIdAndAccountId(addressId, accountId)
                .orElseThrow(() -> BizException.notFound("收货地址不存在"));
    }

    private void apply(UserAddress address, AddressRequest request) {
        address.setContactName(request.contactName().trim());
        address.setContactPhone(request.contactPhone().trim());
        address.setArea(request.area().trim());
        address.setBuilding(request.building().trim());
        address.setRoom(request.room().trim());
    }
}
