package com.example.commerce.application.domain;

import java.time.Instant;
import lombok.Getter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.relational.core.mapping.InsertOnlyProperty;
import org.springframework.util.Assert;

/** 애그리거트 루트의 공통 값. 저장하기 전에는 모두 {@code null}이고, 저장할 때 Spring Data가 채운다. */
@Getter
public abstract class BaseEntity {
    @Id
    private Long id;

    @CreatedDate
    @InsertOnlyProperty
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    protected BaseEntity(Long id) {
        Assert.isTrue(id == null || id > 0, "ID는 0보다 커야 합니다.");

        this.id = id;
    }

    /** 종류와 ID가 같으면 같은 엔티티다. 저장하기 전의 엔티티는 자기 자신과만 같다. */
    @Override
    public final boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }

        return id != null && id.equals(((BaseEntity) other).id);
    }

    /** 저장하면서 ID가 생겨도 값이 바뀌지 않도록 ID를 쓰지 않는다. */
    @Override
    public final int hashCode() {
        return getClass().hashCode();
    }
}
