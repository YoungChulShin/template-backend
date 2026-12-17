package com.example.commerce.adapter.in.web.api.order;

import com.example.commerce.adapter.in.web.api.error.ApiProblemDetail;
import com.example.commerce.adapter.in.web.api.order.dto.PlaceOrderRequest;
import com.example.commerce.adapter.in.web.api.order.dto.PlaceOrderResponse;
import com.example.commerce.application.port.in.order.OrderPlacer;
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
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
@Tag(name = "주문")
public class OrderController {
    private final OrderPlacer orderPlacer;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "주문하기", operationId = "placeOrder", description = "주문 단가는 서버가 상품에서 조회해 확정한다.")
    @ApiResponse(
            responseCode = "201",
            description = "주문 완료",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = PlaceOrderResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "주문 입력이 유효하지 않음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                            {"status":400,"code":"INVALID_REQUEST","detail":"요청 내용을 확인해 주세요."}
                            """)))
    @ApiResponse(
            responseCode = "404",
            description = "주문자 또는 상품이 없음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = {
                                @ExampleObject(name = "주문자 없음", value = """
                                {"status":404,"code":"ORDER_MEMBER_NOT_FOUND","detail":"주문할 회원을 찾을 수 없습니다."}
                                """),
                                @ExampleObject(name = "상품 없음", value = """
                                {"status":404,"code":"PRODUCT_NOT_FOUND","detail":"상품을 찾을 수 없습니다."}
                                """)
                            }))
    @ApiResponse(
            responseCode = "409",
            description = "판매 중지, 재고 부족 또는 동시 변경 충돌",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = {
                                @ExampleObject(name = "판매 중지", value = """
                                {"status":409,"code":"PRODUCT_NOT_ON_SALE","detail":"판매 중인 상품만 주문할 수 있습니다."}
                                """),
                                @ExampleObject(name = "재고 부족", value = """
                                {"status":409,"code":"INSUFFICIENT_STOCK","detail":"상품 재고가 부족합니다."}
                                """),
                                @ExampleObject(name = "동시 변경", value = """
                                {"status":409,"code":"PRODUCT_CONCURRENT_MODIFICATION","detail":"상품 정보가 변경되었습니다. 다시 조회해 주세요."}
                                """)
                            }))
    @ApiResponse(
            responseCode = "503",
            description = "회원 서비스 조회 실패",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                            {"status":503,"code":"ORDER_MEMBER_LOOKUP_UNAVAILABLE","detail":"주문자 정보를 확인할 수 없습니다."}
                            """)))
    PlaceOrderResponse place(@Valid @RequestBody PlaceOrderRequest request) {
        var order = orderPlacer.place(request.toCommand());

        return PlaceOrderResponse.from(order);
    }
}
