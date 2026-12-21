package com.omnexa.gawamo.identity.internal;

import java.util.Set;
import jakarta.servlet.http.*;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;
import com.omnexa.gawamo.shared.web.Failure;

@Component
class BrowserGuard implements WebMvcConfigurer, HandlerInterceptor {
    private final String origin;
    private final Sessions sessions;
    private final Throttle throttle;

    BrowserGuard(Environment env, Sessions sessions, Throttle throttle) {
        origin = env.getRequiredProperty("app.public-base-url");
        this.sessions = sessions;
        this.throttle = throttle;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/v1/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
        String path = req.getRequestURI();
        if (path.contains(";") || path.contains("%")) throw Failure.invalid();
        boolean safe = Set.of("GET","HEAD","OPTIONS").contains(req.getMethod());
        boolean bootstrap = path.equals("/api/v1/auth/csrf");
        if (bootstrap || !safe) {
            String from = req.getHeader("Origin");
            if (((!safe || from != null) && !origin.equals(from)) || "cross-site".equals(req.getHeader("Sec-Fetch-Site")))
                throw new Failure(403,"CSRF_INVALID");
            if (path.startsWith("/api/v1/auth/") || path.equals("/api/v1/assets"))
                throttle.hit(bootstrap ? "bootstrap" : path.equals("/api/v1/assets") ? "upload-ip" : "auth-ip",req.getRemoteAddr(),bootstrap ? 120 : 60);
        }
        if (safe && path.equals("/api/v1/offerings") && req.getParameter("q")!=null)
            throttle.hit("catalog-search",req.getRemoteAddr(),600);
        if (!safe) {
            sessions.csrf(req.getHeader("X-CSRF-Token"));
            if (path.matches("/api/v1/(bookings|quotes|job-requests)(/.*)?|/api/v1/providers/me/schedule"))
                throttle.hit("booking-command",sessions.signedIn().id(),60);
            if (path.matches("/api/v1/conversations(/[^/]+/(messages|block|reports))?"))
                throttle.hit("communication-command",sessions.signedIn().id(),60);
            if ((path.endsWith("/logout") || path.endsWith("/challenge") || req.getMethod().equals("DELETE"))
                    && (req.getContentLengthLong()>0 || req.getHeader("Transfer-Encoding")!=null)) throw Failure.invalid();
            if (path.equals("/api/v1/assets")) sessions.require("CUSTOMER");
            String type = req.getContentType();
            String expected = path.equals("/api/v1/assets") ? "multipart/form-data" : "application/json";
            if (type == null || !type.split(";",2)[0].strip().equalsIgnoreCase(expected))
                throw new Failure(415,"UNSUPPORTED_MEDIA");
        }
        return true;
    }
}
