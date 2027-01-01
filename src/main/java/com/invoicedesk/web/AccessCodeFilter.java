package com.invoicedesk.web;

import com.invoicedesk.config.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Anyone with the link can look. Changing anything needs the access code, when one is set. */
@Component
public class AccessCodeFilter extends OncePerRequestFilter {
    private final byte[] code;

    public AccessCodeFilter(AppProperties properties) {
        this.code = properties.accessCode().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean reads = "GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod());
        if (code.length > 0 && !reads) {
            var given = request.getHeader("X-Access-Code");
            if (given == null || !MessageDigest.isEqual(code, given.getBytes(StandardCharsets.UTF_8))) {
                response.setStatus(401);
                response.setContentType("application/problem+json");
                response.getWriter().write("{\"status\":401,\"title\":\"Unauthorized\",\"detail\":\"Enter the access code to do this.\"}");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
