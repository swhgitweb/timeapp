package com.focus.common;

import com.focus.controller.AuthController;
import com.focus.service.TokenService;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    /** 客户端令牌请求头（uni-app / 原生 App） */
    public static final String TOKEN_HEADER = "X-Token";

    private final TokenService tokenService;

    public AuthInterceptor(TokenService tokenService) { this.tokenService = tokenService; }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 优先按 X-Token 识别；未携带时回退 HttpSession（Web 端不受影响）
        Long userId = tokenService.verify(request.getHeader(TOKEN_HEADER));
        if (userId == null) {
            HttpSession session = request.getSession(false);
            userId = session == null ? null : (Long) session.getAttribute(AuthController.SESSION_USER);
        }
        if (userId == null) throw BizException.unauthorized();
        AuthContext.setUserId(userId);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        AuthContext.clear();
    }
}