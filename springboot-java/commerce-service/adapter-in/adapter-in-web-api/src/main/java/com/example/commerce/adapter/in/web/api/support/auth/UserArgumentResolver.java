package com.example.commerce.adapter.in.web.api.support.auth;

import com.example.commerce.application.domain.user.User;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/** 사용자 헤더를 {@link User}로 바꾼다. 게이트웨이가 인증을 마치고 헤더를 채운다고 가정하므로 인증은 하지 않는다. */
public class UserArgumentResolver implements HandlerMethodArgumentResolver {
    public static final String USER_ID_HEADER = "X-User-Id";

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.getParameterType() == User.class;
    }

    @Override
    public User resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer mavContainer,
            NativeWebRequest request,
            WebDataBinderFactory binderFactory) {
        try {
            return new User(Long.parseLong(request.getHeader(USER_ID_HEADER)));
        } catch (IllegalArgumentException exception) {
            throw new InvalidUserHeaderException(exception);
        }
    }
}
