package com.example.commerce.application.domain;

import lombok.Getter;

/** 삭제할 수 있는 엔티티. 행을 지우지 않고 상태만 바꾸므로, 조회할 때 삭제된 엔티티를 빼야 한다. */
@Getter
public abstract class StatefulEntity extends BaseEntity {
    private EntityStatus entityStatus = EntityStatus.ACTIVE;

    protected StatefulEntity(Long id) {
        super(id);
    }

    public void delete() {
        this.entityStatus = EntityStatus.DELETED;
    }

    public boolean isDeleted() {
        return entityStatus == EntityStatus.DELETED;
    }
}
