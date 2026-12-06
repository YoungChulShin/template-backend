package com.example.member.adapter.driving.web.api.member;

import com.example.member.adapter.driving.web.api.error.ApiProblemDetail;
import com.example.member.adapter.driving.web.api.member.dto.RegisterMemberRequest;
import com.example.member.adapter.driving.web.api.member.dto.RegisterMemberResponse;
import com.example.member.application.port.driving.member.MemberRegister;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "회원")
public class MemberRegistrationController {
    private final MemberRegister memberRegister;

    @PostMapping("/api/v1/members")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "회원 가입", operationId = "registerMember")
    @ApiResponse(
            responseCode = "201",
            description = "회원 가입 성공",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = RegisterMemberResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "필수 값 누락, 입력 형식 오류 또는 최대 길이 초과",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":400,"code":"INVALID_REQUEST","detail":"요청 내용을 확인해 주세요."}
                    """)))
    @ApiResponse(
            responseCode = "409",
            description = "하이픈을 제거한 휴대폰 번호가 이미 가입되어 있음",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ApiProblemDetail.class),
                            examples = @ExampleObject(value = """
                    {"status":409,"code":"DUPLICATE_PHONE_NUMBER","detail":"이미 가입된 휴대폰 번호입니다."}
                    """)))
    RegisterMemberResponse register(@Valid @RequestBody RegisterMemberRequest request) {
        var member = memberRegister.register(request.toCommand());

        return RegisterMemberResponse.from(member);
    }
}
