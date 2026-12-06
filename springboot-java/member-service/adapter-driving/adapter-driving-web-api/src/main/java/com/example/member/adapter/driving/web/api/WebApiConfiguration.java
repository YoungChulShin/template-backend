package com.example.member.adapter.driving.web.api;

import com.example.member.adapter.driving.web.api.error.ApiExceptionHandler;
import com.example.member.adapter.driving.web.api.member.MemberRegistrationController;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({MemberRegistrationController.class, ApiExceptionHandler.class})
public class WebApiConfiguration {}
