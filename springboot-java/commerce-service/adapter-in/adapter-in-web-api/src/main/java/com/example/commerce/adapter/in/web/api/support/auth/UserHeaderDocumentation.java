package com.example.commerce.adapter.in.web.api.support.auth;

import com.example.commerce.application.domain.user.User;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import java.math.BigDecimal;
import java.util.Arrays;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.web.method.HandlerMethod;

/** {@link User}를 받는 API의 OpenAPI 문서에 사용자 헤더를 추가한다. */
public class UserHeaderDocumentation implements OperationCustomizer {
    static {
        // User는 헤더에서 만들므로 요청 파라미터로 문서화하지 않는다.
        SpringDocUtils.getConfig().addRequestWrapperToIgnore(User.class);
    }

    @Override
    public Operation customize(Operation operation, HandlerMethod handlerMethod) {
        var receivesUser = Arrays.stream(handlerMethod.getMethodParameters())
                .anyMatch(parameter -> parameter.getParameterType() == User.class);
        if (!receivesUser) {
            return operation;
        }

        var idSchema = new IntegerSchema().format("int64");
        idSchema.setMinimum(BigDecimal.ONE);

        return operation.addParametersItem(new HeaderParameter()
                .name(UserArgumentResolver.USER_ID_HEADER)
                .description("요청 사용자 ID. 회원 ID와 같다.")
                .required(true)
                .schema(idSchema)
                .example(42));
    }
}
