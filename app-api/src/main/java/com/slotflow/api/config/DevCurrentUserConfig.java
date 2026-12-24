package com.slotflow.api.config;

import com.slotflow.common.user.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Dev-only CurrentUser implementation reading X-Student-Id from request headers.
 * Disabled in bench/prod profiles where Redis token auth (auth module) must be used.
 */
@Configuration
@Profile("dev")
public class DevCurrentUserConfig {

    public static final String HEADER_STUDENT_ID = "X-Student-Id";

    @Bean
    public CurrentUser devCurrentUser() {
        return new CurrentUser() {
            @Override
            public Long getStudentId() {
                ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
                if (attrs == null) {
                    return null;
                }
                HttpServletRequest request = attrs.getRequest();
                String value = request.getHeader(HEADER_STUDENT_ID);
                if (value == null || value.isBlank()) {
                    return null;
                }
                try {
                    return Long.parseLong(value.trim());
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }

            @Override
            public String getName() {
                Long id = getStudentId();
                return id == null ? null : "dev-student-" + id;
            }

            @Override
            public String getRole() {
                return getStudentId() == null ? null : "STUDENT";
            }
        };
    }
}
