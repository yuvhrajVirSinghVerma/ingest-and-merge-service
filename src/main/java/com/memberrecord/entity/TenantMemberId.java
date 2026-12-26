package com.memberrecord.entity;

import java.io.Serializable;
import java.util.Objects;

/** Composite key shared by the tables that hold one row per member. */
public class TenantMemberId implements Serializable {

    private String tenantId;
    private String memberKey;

    public TenantMemberId() {
    }

    public TenantMemberId(String tenantId, String memberKey) {
        this.tenantId = tenantId;
        this.memberKey = memberKey;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof TenantMemberId that
                && Objects.equals(tenantId, that.tenantId) && Objects.equals(memberKey, that.memberKey);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tenantId, memberKey);
    }
}
