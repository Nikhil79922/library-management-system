package com.nikkssy.library_management.services.helper.notifications;

import com.nikkssy.library_management.config.mailDetails.MailProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.time.Year;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class EmailTemplateService {

    private final TemplateEngine templateEngine;
    private final MailProperties mailProperties;

    public String render(String template, Map<String, Object> variables) {
        Context context = new Context();
        context.setVariables(variables);
        context.setVariable("appName", mailProperties.appName());
        context.setVariable("appUrl", mailProperties.appUrl());
        context.setVariable("supportEmail", mailProperties.supportEmail());
        context.setVariable("address", mailProperties.address());
        context.setVariable("year", Year.now().getValue());
        return templateEngine.process("email/" + template, context);
    }
}