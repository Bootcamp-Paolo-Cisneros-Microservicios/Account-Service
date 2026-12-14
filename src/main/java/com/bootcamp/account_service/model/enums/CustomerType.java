package com.bootcamp.account_service.model.enums;

public enum CustomerType {
    PERSONAL,
    VIP,
    BUSINESS,
    PYME;

    public boolean isPersonal() {
        return this == PERSONAL || this == VIP;
    }

    public boolean isBusiness() {
        return this == BUSINESS || this == PYME;
    }
}