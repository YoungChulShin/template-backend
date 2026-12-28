package com.example.member.adapter.in.web.api.member;

import com.example.member.adapter.in.web.api.member.dto.FindMemberResponse;
import com.example.member.adapter.in.web.api.member.dto.LoginMemberRequest;
import com.example.member.adapter.in.web.api.member.dto.LoginMemberResponse;
import com.example.member.adapter.in.web.api.member.dto.RegisterMemberRequest;
import com.example.member.adapter.in.web.api.member.dto.RegisterMemberResponse;
import com.example.member.adapter.in.web.api.support.error.ApiErrors;
import com.example.member.adapter.in.web.api.support.response.ApiResponse;
import com.example.member.application.port.in.member.MemberFinder;
import com.example.member.application.port.in.member.MemberRegister;
import com.example.member.application.support.error.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/members", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "회원")
public class MemberController {
    private final MemberRegister memberRegister;
    private final MemberFinder memberFinder;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "회원 가입", operationId = "registerMember")
    @ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.DUPLICATE_PHONE_NUMBER})
    ApiResponse<RegisterMemberResponse> register(@Valid @RequestBody RegisterMemberRequest request) {
        var member = memberRegister.register(request.toCommand());

        return ApiResponse.ok(RegisterMemberResponse.from(member));
    }

    @PostMapping("/login")
    @Operation(
            summary = "회원 로그인",
            operationId = "loginMember",
            description = "가입한 휴대폰 번호로 회원을 찾아 반환한다. 비밀번호나 인증 번호로 본인인지 확인하지 않는다.")
    @ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.MEMBER_NOT_FOUND})
    ApiResponse<LoginMemberResponse> login(@Valid @RequestBody LoginMemberRequest request) {
        var member = memberFinder.find(request.toPhoneNumber());

        return ApiResponse.ok(LoginMemberResponse.from(member));
    }

    @GetMapping("/{memberId}")
    @Operation(summary = "회원 조회", operationId = "findMember")
    @ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.MEMBER_NOT_FOUND})
    ApiResponse<FindMemberResponse> find(
            @Parameter(description = "회원 ID", example = "42")
                    @Min(value = 1, message = "회원 ID는 1 이상이어야 합니다.")
                    @PathVariable("memberId")
                    long memberId) {
        var member = memberFinder.find(memberId);

        return ApiResponse.ok(FindMemberResponse.from(member));
    }
}
