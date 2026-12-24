package com.example.commerce.adapter.in.web.api.support.error;

import com.example.commerce.adapter.in.web.api.support.response.ErrorDetail;
import com.example.commerce.application.support.error.ErrorCode;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.media.BooleanSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.web.method.HandlerMethod;

/** {@link ApiErrors}에 적은 오류를 OpenAPI 문서에 추가한다. */
public class ApiErrorsDocumentation implements OperationCustomizer {
    @Override
    public Operation customize(Operation operation, HandlerMethod handlerMethod) {
        var errors = handlerMethod.getMethodAnnotation(ApiErrors.class);
        if (errors == null) {
            return operation;
        }

        Arrays.stream(errors.value())
                .collect(Collectors.groupingBy(ErrorStatus::of, TreeMap::new, Collectors.toList()))
                .forEach((status, errorCodes) ->
                        operation.getResponses().addApiResponse(String.valueOf(status.value()), response(errorCodes)));

        return operation;
    }

    private static ApiResponse response(List<ErrorCode> errorCodes) {
        var content = new MediaType().schema(errorSchema());
        errorCodes.forEach(errorCode -> content.addExamples(errorCode.getCode(), example(errorCode)));

        return new ApiResponse()
                .description(errorCodes.stream().map(ErrorCode::getMessage).collect(Collectors.joining("<br>")))
                .content(
                        new Content().addMediaType(org.springframework.http.MediaType.APPLICATION_JSON_VALUE, content));
    }

    private static Schema<?> errorSchema() {
        var schema = new ObjectSchema();
        schema.addProperty("success", new BooleanSchema().example(false));
        schema.addProperty("data", new Schema<>().description("항상 null"));
        schema.addProperty("error", new Schema<>().$ref(ErrorDetail.class.getSimpleName()));
        schema.required(List.of("success", "error"));
        return schema;
    }

    private static Example example(ErrorCode errorCode) {
        // 객체를 그대로 넣으면 문서에서 null인 data가 빠진다.
        var body = Json.mapper().createObjectNode().put("success", false).putNull("data");
        body.putObject("error").put("code", errorCode.getCode()).put("message", errorCode.getMessage());

        return new Example().summary(errorCode.getMessage()).value(body);
    }
}
