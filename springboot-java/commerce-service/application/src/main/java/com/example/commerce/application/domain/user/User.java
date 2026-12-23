package com.example.commerce.application.domain.user;

import org.springframework.util.Assert;

/** API를 호출한 사용자. 지금은 회원만 있으므로 ID가 곧 회원 ID다. 요청마다 만들며 저장하지 않는다. */
public record User(long id) {
    public User {
        Assert.isTrue(id > 0, "사용자 ID는 0보다 커야 합니다.");
    }
}
