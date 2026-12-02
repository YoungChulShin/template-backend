package com.example.member.adapter.driving.web.api.member;

import com.example.member.adapter.driving.web.api.member.dto.RegisterMemberRequest;
import com.example.member.adapter.driving.web.api.member.dto.RegisterMemberResponse;
import com.example.member.application.port.driving.member.MemberRegister;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MemberRegistrationController {
    private final MemberRegister memberRegister;

    @PostMapping("/api/v1/members")
    @ResponseStatus(HttpStatus.CREATED)
    RegisterMemberResponse register(@Valid @RequestBody RegisterMemberRequest request) {
        var member = memberRegister.register(request.toCommand());

        return RegisterMemberResponse.from(member);
    }
}
