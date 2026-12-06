package com.example.commerce.adapter.driving.web.api.product;

import com.example.commerce.adapter.driving.web.api.error.ApiProblemDetail;
import com.example.commerce.adapter.driving.web.api.product.dto.RegisterProductRequest;
import com.example.commerce.adapter.driving.web.api.product.dto.RegisterProductResponse;
import com.example.commerce.application.port.driving.product.ProductRegister;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
@Tag(name = "상품")
public class ProductController {
    private final ProductRegister productRegister;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "상품 등록", operationId = "registerProduct")
    @ApiResponse(
            responseCode = "201",
            description = "상품 등록 성공",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = RegisterProductResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "필수 값 누락, 입력 형식 오류 또는 허용 범위 초과",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":400,"code":"INVALID_REQUEST","detail":"요청 내용을 확인해 주세요."}
                    """)))
    RegisterProductResponse register(@Valid @RequestBody RegisterProductRequest request) {
        var product = productRegister.register(request.toCommand());

        return RegisterProductResponse.from(product);
    }
}
