package com.example.commerce.adapter.in.web.api.support.error;

import com.example.commerce.application.support.error.ErrorCode;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** API가 반환할 수 있는 오류. OpenAPI 문서에 HTTP 상태별 응답과 예시를 추가한다. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ApiErrors {
    ErrorCode[] value();
}
