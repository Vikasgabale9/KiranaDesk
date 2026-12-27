package com.kirana.identity.application;

import com.kirana.identity.api.IdentityResponses;
import com.kirana.identity.domain.UserAccount;
import com.kirana.shop.domain.ShopMembership;
import org.springframework.stereotype.Component;

@Component
public class IdentityMapper {
    public IdentityResponses.UserView user(UserAccount user) {
        return new IdentityResponses.UserView(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(), user.isMustChangePassword(), user.getLastLoginAt());
    }
    public IdentityResponses.ShopView shop(ShopMembership membership) {
        var shop = membership.getShop();
        return new IdentityResponses.ShopView(shop.getId(), shop.getName(), shop.getPhone(), shop.getAddress(), shop.getGstin(),
                shop.getCurrency(), shop.getTimezone(), shop.getFinancialYearStartMonth(), shop.getStatus().name(), membership.getRole().name());
    }
}
