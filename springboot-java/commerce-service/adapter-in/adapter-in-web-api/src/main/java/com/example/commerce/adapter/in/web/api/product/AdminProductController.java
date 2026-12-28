package com.example.commerce.adapter.in.web.api.product;

import com.example.commerce.adapter.in.web.api.product.dto.RegisterProductRequest;
import com.example.commerce.adapter.in.web.api.product.dto.RegisterProductResponse;
import com.example.commerce.adapter.in.web.api.product.dto.UpdateProductInfoRequest;
import com.example.commerce.adapter.in.web.api.product.dto.UpdateProductInfoResponse;
import com.example.commerce.adapter.in.web.api.support.error.ApiErrors;
import com.example.commerce.adapter.in.web.api.support.response.ApiResponse;
import com.example.commerce.application.port.in.product.AdminProductManager;
import com.example.commerce.application.support.error.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/admin/products", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "상품")
public class AdminProductController {
    private final AdminProductManager adminProductManager;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "상품 등록", operationId = "registerProduct")
    @ApiErrors(ErrorCode.INVALID_REQUEST)
    ApiResponse<RegisterProductResponse> register(@Valid @RequestBody RegisterProductRequest request) {
        var product = adminProductManager.register(request.toCommand());

        return ApiResponse.ok(RegisterProductResponse.from(product));
    }

    @PatchMapping("/{productId}")
    @Operation(summary = "상품 정보 수정", operationId = "updateProductInfo")
    @ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.PRODUCT_NOT_FOUND})
    ApiResponse<UpdateProductInfoResponse> updateInfo(
            @Parameter(description = "상품 ID", example = "42")
                    @Min(value = 1, message = "상품 ID는 1 이상이어야 합니다.")
                    @PathVariable("productId")
                    long productId,
            @Valid @RequestBody UpdateProductInfoRequest request) {
        var product = adminProductManager.updateInfo(productId, request.toCommand());

        return ApiResponse.ok(UpdateProductInfoResponse.from(product));
    }

    @PostMapping("/{productId}/stop-sale")
    @Operation(summary = "상품 판매 중지", operationId = "stopProductSale")
    @ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.PRODUCT_NOT_FOUND})
    ApiResponse<Void> stopSale(
            @Parameter(description = "상품 ID", example = "42")
                    @Min(value = 1, message = "상품 ID는 1 이상이어야 합니다.")
                    @PathVariable("productId")
                    long productId) {
        adminProductManager.stopSale(productId);

        return ApiResponse.ok();
    }

    @PostMapping("/{productId}/resume-sale")
    @Operation(summary = "상품 판매 재개", operationId = "resumeProductSale")
    @ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.PRODUCT_NOT_FOUND})
    ApiResponse<Void> resumeSale(
            @Parameter(description = "상품 ID", example = "42")
                    @Min(value = 1, message = "상품 ID는 1 이상이어야 합니다.")
                    @PathVariable("productId")
                    long productId) {
        adminProductManager.resumeSale(productId);

        return ApiResponse.ok();
    }

    @DeleteMapping("/{productId}")
    @Operation(summary = "상품 삭제", operationId = "deleteProduct", description = "삭제한 상품은 되살릴 수 없다. 이미 받은 주문에는 영향이 없다.")
    @ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.PRODUCT_NOT_FOUND})
    ApiResponse<Void> delete(
            @Parameter(description = "상품 ID", example = "42")
                    @Min(value = 1, message = "상품 ID는 1 이상이어야 합니다.")
                    @PathVariable("productId")
                    long productId) {
        adminProductManager.delete(productId);

        return ApiResponse.ok();
    }
}
