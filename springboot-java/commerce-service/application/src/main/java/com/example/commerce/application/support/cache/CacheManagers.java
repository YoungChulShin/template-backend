package com.example.commerce.application.support.cache;

/** 캐시의 저장 위치. 캐시 어댑터가 같은 이름의 CacheManager 빈을 등록한다. */
public final class CacheManagers {
    /** 서버마다 메모리에 따로 저장한다. 값이 바뀌어도 다른 서버에는 보관 시간이 지나야 반영된다. */
    public static final String LOCAL = "localCacheManager";

    /** 모든 서버가 함께 쓰는 저장소에 저장한다. 트랜잭션에서 지우면 커밋된 뒤에 지운다. */
    public static final String SHARED = "sharedCacheManager";

    private CacheManagers() {}
}
