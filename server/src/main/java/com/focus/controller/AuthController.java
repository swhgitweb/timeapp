package com.focus.controller;

import com.focus.common.CommonResult;
import com.focus.dto.AuthReq;
import com.focus.entity.AppUser;
import com.focus.service.AuthService;
import com.focus.service.TokenService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpSession;
import javax.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    public static final String SESSION_USER = "LOGIN_USER_ID";
    private final AuthService authService;
    private final TokenService tokenService;

    public AuthController(AuthService authService, TokenService tokenService) {
        this.authService = authService;
        this.tokenService = tokenService;
    }

    @GetMapping("/status")
    public CommonResult<Map<String, Object>> status(HttpSession session) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("initialized", authService.initialized());
        Long userId = (Long) session.getAttribute(SESSION_USER);
        AppUser user = userId == null ? null : authService.currentUser(userId);
        result.put("authenticated", user != null);
        result.put("user", user == null ? null : authService.toVO(user));
        return CommonResult.ok(result);
    }

    @PostMapping("/initialize")
    public CommonResult<Map<String, Object>> initialize(@Valid @RequestBody AuthReq req, HttpSession session) {
        AppUser user = authService.initialize(req);
        session.setAttribute(SESSION_USER, user.getId());
        return CommonResult.ok(authService.toVO(user));
    }

    @PostMapping("/login")
    public CommonResult<Map<String, Object>> login(@Valid @RequestBody AuthReq req, HttpSession session) {
        AppUser user = authService.login(req);
        session.setAttribute(SESSION_USER, user.getId());
        return CommonResult.ok(authService.toVO(user));
    }

    @PostMapping("/logout")
    public CommonResult<Void> logout(HttpSession session) {
        session.invalidate();
        return CommonResult.ok();
    }

    @GetMapping("/me")
    public CommonResult<Map<String, Object>> me(HttpSession session) {
        return CommonResult.ok(authService.toVO(authService.requireUser((Long) session.getAttribute(SESSION_USER))));
    }

    // ---------- 客户端 Token 登录（uni-app / 原生 App 使用，Web 端仍走上面的 Session） ----------

    /** 登录并签发令牌 */
    @PostMapping("/token/login")
    public CommonResult<Map<String, Object>> tokenLogin(@Valid @RequestBody AuthReq req) {
        AppUser user = authService.login(req);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("token", tokenService.issue(user.getId()));
        result.put("expiresIn", TokenService.EXPIRE_SECONDS);
        result.put("user", authService.toVO(user));
        return CommonResult.ok(result);
    }

    /** 用令牌探测登录态；令牌失效时返回 authenticated=false，不抛 401。 */
    @GetMapping("/token/status")
    public CommonResult<Map<String, Object>> tokenStatus(
            @RequestHeader(value = "X-Token", required = false) String token) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("initialized", authService.initialized());
        Long userId = tokenService.verify(token);
        AppUser user = userId == null ? null : authService.currentUser(userId);
        result.put("authenticated", user != null);
        result.put("user", user == null ? null : authService.toVO(user));
        return CommonResult.ok(result);
    }

    /** 注销当前令牌 */
    @PostMapping("/token/logout")
    public CommonResult<Void> tokenLogout(@RequestHeader(value = "X-Token", required = false) String token) {
        tokenService.revoke(token);
        return CommonResult.ok();
    }
}
