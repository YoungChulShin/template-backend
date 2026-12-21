package com.example.commerce.adapter.in.web.api.order;

import com.example.commerce.adapter.in.web.api.error.ApiProblemDetail;
import com.example.commerce.adapter.in.web.api.order.dto.FindOrderResponse;
import com.example.commerce.adapter.in.web.api.order.dto.ListOrdersResponse;
import com.example.commerce.adapter.in.web.api.order.dto.PlaceOrderRequest;
import com.example.commerce.adapter.in.web.api.order.dto.PlaceOrderResponse;
import com.example.commerce.application.domain.order.OrderSearch;
import com.example.commerce.application.domain.order.OrderStatus;
import com.example.commerce.application.port.in.order.OrderCanceler;
import com.example.commerce.application.port.in.order.OrderFinder;
import com.example.commerce.application.port.in.order.OrderManager;
import com.example.commerce.application.port.in.order.OrderPlacer;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
@Tag(name = "주문")
public class OrderController {
    /** 게이트웨이가 인증한 회원 ID를 전달하는 헤더. 인증을 붙이기 전까지 요청자를 식별하는 데 쓴다. */
    static final String MEMBER_ID_HEADER = "X-Member-Id";

    private final OrderPlacer orderPlacer;
    private final OrderFinder orderFinder;
    private final OrderManager orderManager;
    private final OrderCanceler orderCanceler;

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
            description = "판매 중지 또는 재고 부족",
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

    @GetMapping("/{orderId}")
    @Operation(
            summary = "주문 상세 조회",
            operationId = "findOrder",
            description = "요청한 회원의 주문만 조회한다. 다른 회원의 주문은 없는 주문과 같게 404를 반환한다.")
    @ApiResponse(
            responseCode = "200",
            description = "주문 조회 성공",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = FindOrderResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "주문 ID 또는 요청 회원 ID가 없거나 유효하지 않음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                            {"status":400,"code":"INVALID_REQUEST","detail":"요청 내용을 확인해 주세요."}
                            """)))
    @ApiResponse(
            responseCode = "404",
            description = "주문이 없거나 요청한 회원의 주문이 아님",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                            {"status":404,"code":"ORDER_NOT_FOUND","detail":"주문을 찾을 수 없습니다."}
                            """)))
    FindOrderResponse find(
            @Parameter(description = "주문 ID", example = "86")
                    @Min(value = 1, message = "주문 ID는 1 이상이어야 합니다.")
                    @PathVariable("orderId")
                    long orderId,
            @Parameter(in = ParameterIn.HEADER, description = "요청 회원 ID", example = "42")
                    @Min(value = 1, message = "요청 회원 ID는 1 이상이어야 합니다.")
                    @RequestHeader(MEMBER_ID_HEADER)
                    long memberId) {
        return FindOrderResponse.from(orderFinder.find(orderId, memberId));
    }

    @GetMapping
    @Operation(summary = "내 주문 목록 조회", operationId = "listOrders", description = "요청한 회원의 주문을 최신순으로 조회한다.")
    @ApiResponse(
            responseCode = "200",
            description = "주문 목록 조회 성공",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ListOrdersResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "요청 회원 ID, 주문 상태 또는 페이지 값이 없거나 유효하지 않음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                            {"status":400,"code":"INVALID_REQUEST","detail":"요청 내용을 확인해 주세요."}
                            """)))
    ListOrdersResponse list(
            @Parameter(in = ParameterIn.HEADER, description = "요청 회원 ID", example = "42")
                    @Min(value = 1, message = "요청 회원 ID는 1 이상이어야 합니다.")
                    @RequestHeader(MEMBER_ID_HEADER)
                    long memberId,
            @Parameter(description = "주문 상태를 지정하면 해당 상태만 조회한다") @RequestParam(name = "status", required = false)
                    OrderStatus status,
            @Parameter(description = "0부터 시작하는 페이지 번호")
                    @RequestParam(name = "page", defaultValue = "0")
                    @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.")
                    @Max(value = OrderSearch.MAX_PAGE, message = "페이지 번호가 허용 범위를 벗어났습니다.")
                    int page,
            @Parameter(description = "페이지당 주문 수")
                    @RequestParam(name = "size", defaultValue = "20")
                    @Min(value = 1, message = "페이지 크기는 1 이상이어야 합니다.")
                    @Max(value = OrderSearch.MAX_SIZE, message = "페이지 크기는 100 이하여야 합니다.")
                    int size) {
        var search = new OrderSearch(memberId, Optional.ofNullable(status), page, size);

        return ListOrdersResponse.from(orderFinder.findAll(search));
    }

    @PostMapping("/{orderId}/ship")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
            summary = "주문 발송 처리",
            operationId = "shipOrder",
            description = "운영자가 주문 완료 상태의 주문을 배송 중으로 바꾼다. 커밋 후 주문자에게 발송 알림톡을 보내며, 알림 실패는 처리 결과에 영향을 주지 않는다.")
    @ApiResponse(responseCode = "204", description = "발송 처리 성공")
    @ApiResponse(
            responseCode = "400",
            description = "주문 ID가 유효하지 않음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                            {"status":400,"code":"INVALID_REQUEST","detail":"요청 내용을 확인해 주세요."}
                            """)))
    @ApiResponse(
            responseCode = "404",
            description = "주문이 없음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                            {"status":404,"code":"ORDER_NOT_FOUND","detail":"주문을 찾을 수 없습니다."}
                            """)))
    @ApiResponse(
            responseCode = "409",
            description = "주문 완료 상태가 아니거나 다른 요청이 주문을 먼저 변경함",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = {
                                @ExampleObject(name = "처리할 수 없는 상태", value = """
                                {"status":409,"code":"ORDER_STATUS_NOT_ALLOWED","detail":"현재 주문 상태에서는 처리할 수 없습니다."}
                                """),
                                @ExampleObject(name = "동시 변경", value = """
                                {"status":409,"code":"ORDER_CONCURRENT_MODIFICATION","detail":"다른 요청이 주문을 먼저 변경했습니다. 다시 시도해 주세요."}
                                """)
                            }))
    void ship(
            @Parameter(description = "주문 ID", example = "86")
                    @Min(value = 1, message = "주문 ID는 1 이상이어야 합니다.")
                    @PathVariable("orderId")
                    long orderId) {
        orderManager.ship(orderId);
    }

    @PostMapping("/{orderId}/deliver")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "주문 배송 완료 처리", operationId = "deliverOrder", description = "운영자가 배송 중 상태의 주문을 배송 완료로 바꾼다.")
    @ApiResponse(responseCode = "204", description = "배송 완료 처리 성공")
    @ApiResponse(
            responseCode = "400",
            description = "주문 ID가 유효하지 않음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                            {"status":400,"code":"INVALID_REQUEST","detail":"요청 내용을 확인해 주세요."}
                            """)))
    @ApiResponse(
            responseCode = "404",
            description = "주문이 없음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                            {"status":404,"code":"ORDER_NOT_FOUND","detail":"주문을 찾을 수 없습니다."}
                            """)))
    @ApiResponse(
            responseCode = "409",
            description = "배송 중 상태가 아니거나 다른 요청이 주문을 먼저 변경함",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = {
                                @ExampleObject(name = "처리할 수 없는 상태", value = """
                                {"status":409,"code":"ORDER_STATUS_NOT_ALLOWED","detail":"현재 주문 상태에서는 처리할 수 없습니다."}
                                """),
                                @ExampleObject(name = "동시 변경", value = """
                                {"status":409,"code":"ORDER_CONCURRENT_MODIFICATION","detail":"다른 요청이 주문을 먼저 변경했습니다. 다시 시도해 주세요."}
                                """)
                            }))
    void deliver(
            @Parameter(description = "주문 ID", example = "86")
                    @Min(value = 1, message = "주문 ID는 1 이상이어야 합니다.")
                    @PathVariable("orderId")
                    long orderId) {
        orderManager.deliver(orderId);
    }

    @PostMapping("/{orderId}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
            summary = "주문 취소",
            operationId = "cancelOrder",
            description =
                    "요청한 회원의 주문 완료 상태 주문을 취소하고 재고를 복원한다. 다른 회원의 주문은 없는 주문과 같게 404를 반환한다. 커밋 후 주문자에게 취소 문자를 보내며, 알림 실패는 처리 결과에 영향을 주지 않는다.")
    @ApiResponse(responseCode = "204", description = "주문 취소 성공")
    @ApiResponse(
            responseCode = "400",
            description = "주문 ID 또는 요청 회원 ID가 없거나 유효하지 않음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                            {"status":400,"code":"INVALID_REQUEST","detail":"요청 내용을 확인해 주세요."}
                            """)))
    @ApiResponse(
            responseCode = "404",
            description = "주문이 없거나 요청한 회원의 주문이 아님",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                            {"status":404,"code":"ORDER_NOT_FOUND","detail":"주문을 찾을 수 없습니다."}
                            """)))
    @ApiResponse(
            responseCode = "409",
            description = "주문 완료 상태가 아니거나 다른 요청이 주문을 먼저 변경함",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = {
                                @ExampleObject(name = "처리할 수 없는 상태", value = """
                                {"status":409,"code":"ORDER_STATUS_NOT_ALLOWED","detail":"현재 주문 상태에서는 처리할 수 없습니다."}
                                """),
                                @ExampleObject(name = "동시 변경", value = """
                                {"status":409,"code":"ORDER_CONCURRENT_MODIFICATION","detail":"다른 요청이 주문을 먼저 변경했습니다. 다시 시도해 주세요."}
                                """)
                            }))
    void cancel(
            @Parameter(description = "주문 ID", example = "86")
                    @Min(value = 1, message = "주문 ID는 1 이상이어야 합니다.")
                    @PathVariable("orderId")
                    long orderId,
            @Parameter(in = ParameterIn.HEADER, description = "요청 회원 ID", example = "42")
                    @Min(value = 1, message = "요청 회원 ID는 1 이상이어야 합니다.")
                    @RequestHeader(MEMBER_ID_HEADER)
                    long memberId) {
        orderCanceler.cancel(orderId, memberId);
    }
}
