package com.example.commerce.adapter.in.web.api.product;

import com.example.commerce.adapter.in.web.api.error.ApiProblemDetail;
import com.example.commerce.adapter.in.web.api.product.dto.ProductPageResponse;
import com.example.commerce.adapter.in.web.api.product.dto.ProductResponse;
import com.example.commerce.adapter.in.web.api.product.dto.RegisterProductRequest;
import com.example.commerce.adapter.in.web.api.product.dto.RegisterProductResponse;
import com.example.commerce.adapter.in.web.api.product.dto.UpdateProductRequest;
import com.example.commerce.adapter.in.web.api.product.dto.UpdateProductResponse;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.domain.product.SaleStatus;
import com.example.commerce.application.port.in.product.ProductFinder;
import com.example.commerce.application.port.in.product.ProductManager;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
@Tag(name = "상품")
public class ProductController {
    private final ProductManager productManager;
    private final ProductFinder productFinder;

    @GetMapping
    @Operation(summary = "상품 목록 조회", operationId = "listProducts")
    @ApiResponse(
            responseCode = "200",
            description = "상품 목록 조회 성공",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ProductPageResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "판매 상태 또는 페이지 값이 유효하지 않음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":400,"code":"INVALID_REQUEST","detail":"요청 내용을 확인해 주세요."}
                    """)))
    ProductPageResponse list(
            @Parameter(description = "판매 상태를 지정하면 해당 상태만 조회한다") @RequestParam(name = "saleStatus", required = false)
                    SaleStatus saleStatus,
            @Parameter(description = "0부터 시작하는 페이지 번호")
                    @RequestParam(name = "page", defaultValue = "0")
                    @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.")
                    @Max(value = ProductSearch.MAX_PAGE, message = "페이지 번호가 허용 범위를 벗어났습니다.")
                    int page,
            @Parameter(description = "페이지당 상품 수")
                    @RequestParam(name = "size", defaultValue = "20")
                    @Min(value = 1, message = "페이지 크기는 1 이상이어야 합니다.")
                    @Max(value = ProductSearch.MAX_SIZE, message = "페이지 크기는 100 이하여야 합니다.")
                    int size) {
        var search = new ProductSearch(Optional.ofNullable(saleStatus), page, size);

        return ProductPageResponse.from(productFinder.findAll(search));
    }

    @GetMapping("/{productId}")
    @Operation(summary = "상품 상세 조회", operationId = "findProduct")
    @ApiResponse(
            responseCode = "200",
            description = "상품 조회 성공",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ProductResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "상품 ID가 유효하지 않음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":400,"code":"INVALID_REQUEST","detail":"요청 내용을 확인해 주세요."}
                    """)))
    @ApiResponse(
            responseCode = "404",
            description = "해당 ID의 상품이 없음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":404,"code":"PRODUCT_NOT_FOUND","detail":"상품을 찾을 수 없습니다."}
                    """)))
    ProductResponse find(
            @Parameter(description = "상품 ID", example = "42")
                    @Min(value = 1, message = "상품 ID는 1 이상이어야 합니다.")
                    @PathVariable("productId")
                    long productId) {
        return ProductResponse.from(productFinder.find(productId));
    }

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
        var product = productManager.register(request.toCommand());

        return RegisterProductResponse.from(product);
    }

    @PatchMapping("/{productId}")
    @Operation(summary = "상품 정보 수정", operationId = "updateProductInfo")
    @ApiResponse(
            responseCode = "200",
            description = "상품 정보 수정 성공",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = UpdateProductResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "상품 ID 또는 이름·가격이 유효하지 않음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":400,"code":"INVALID_REQUEST","detail":"요청 내용을 확인해 주세요."}
                    """)))
    @ApiResponse(
            responseCode = "404",
            description = "해당 ID의 상품이 없음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":404,"code":"PRODUCT_NOT_FOUND","detail":"상품을 찾을 수 없습니다."}
                    """)))
    @ApiResponse(
            responseCode = "409",
            description = "다른 요청이 상품을 먼저 변경함",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":409,"code":"PRODUCT_CONCURRENT_MODIFICATION","detail":"상품 정보가 변경되었습니다. 다시 조회해 주세요."}
                    """)))
    UpdateProductResponse updateInfo(
            @Parameter(description = "상품 ID", example = "42")
                    @Min(value = 1, message = "상품 ID는 1 이상이어야 합니다.")
                    @PathVariable("productId")
                    long productId,
            @Valid @RequestBody UpdateProductRequest request) {
        var product = productManager.updateInfo(productId, request.toCommand());

        return UpdateProductResponse.from(product);
    }

    @PostMapping("/{productId}/stop-sale")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "상품 판매 중지", operationId = "stopProductSale")
    @ApiResponse(responseCode = "204", description = "상품 판매 중지 성공")
    @ApiResponse(
            responseCode = "400",
            description = "상품 ID가 유효하지 않음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":400,"code":"INVALID_REQUEST","detail":"요청 내용을 확인해 주세요."}
                    """)))
    @ApiResponse(
            responseCode = "404",
            description = "해당 ID의 상품이 없음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":404,"code":"PRODUCT_NOT_FOUND","detail":"상품을 찾을 수 없습니다."}
                    """)))
    @ApiResponse(
            responseCode = "409",
            description = "다른 요청이 상품을 먼저 변경함",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":409,"code":"PRODUCT_CONCURRENT_MODIFICATION","detail":"상품 정보가 변경되었습니다. 다시 조회해 주세요."}
                    """)))
    void stopSale(
            @Parameter(description = "상품 ID", example = "42")
                    @Min(value = 1, message = "상품 ID는 1 이상이어야 합니다.")
                    @PathVariable("productId")
                    long productId) {
        productManager.stopSale(productId);
    }

    @PostMapping("/{productId}/resume-sale")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "상품 판매 재개", operationId = "resumeProductSale")
    @ApiResponse(responseCode = "204", description = "상품 판매 재개 성공")
    @ApiResponse(
            responseCode = "400",
            description = "상품 ID가 유효하지 않음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":400,"code":"INVALID_REQUEST","detail":"요청 내용을 확인해 주세요."}
                    """)))
    @ApiResponse(
            responseCode = "404",
            description = "해당 ID의 상품이 없음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":404,"code":"PRODUCT_NOT_FOUND","detail":"상품을 찾을 수 없습니다."}
                    """)))
    @ApiResponse(
            responseCode = "409",
            description = "다른 요청이 상품을 먼저 변경함",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":409,"code":"PRODUCT_CONCURRENT_MODIFICATION","detail":"상품 정보가 변경되었습니다. 다시 조회해 주세요."}
                    """)))
    void resumeSale(
            @Parameter(description = "상품 ID", example = "42")
                    @Min(value = 1, message = "상품 ID는 1 이상이어야 합니다.")
                    @PathVariable("productId")
                    long productId) {
        productManager.resumeSale(productId);
    }
}
