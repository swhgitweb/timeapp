package com.focus.service;

import com.focus.entity.AuthToken;
import com.focus.mapper.AuthTokenMapper;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDateTime;

/** 客户端令牌签发与校验：不透明随机串，30 天有效，可撤销。 */
@Service
public class TokenService {

    /** Token 有效天数 */
    public static final int EXPIRE_DAYS = 30;
    /** 有效秒数，供前端展示/计算 */
    public static final long EXPIRE_SECONDS = EXPIRE_DAYS * 24L * 3600L;

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private final AuthTokenMapper mapper;
    private final SecureRandom random = new SecureRandom();

    public TokenService(AuthTokenMapper mapper) { this.mapper = mapper; }

    /** 签发新令牌，同一用户的历史过期令牌顺带清理。 */
    public String issue(Long userId) {
        mapper.purgeExpired(userId);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        AuthToken token = new AuthToken();
        token.setUserId(userId);
        token.setToken(toHex(bytes));
        token.setExpiresAt(LocalDateTime.now().plusDays(EXPIRE_DAYS));
        mapper.insert(token);
        return token.getToken();
    }

    /** 校验令牌并刷新最后使用时间；无效返回 null。 */
    public Long verify(String token) {
        if (token == null || token.trim().isEmpty()) return null;
        AuthToken record = mapper.selectValid(token.trim());
        if (record == null) return null;
        mapper.touch(record.getId());
        return record.getUserId();
    }

    public void revoke(String token) {
        if (token == null || token.trim().isEmpty()) return;
        mapper.deleteByToken(token.trim());
    }

    private static String toHex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = HEX[v >>> 4];
            out[i * 2 + 1] = HEX[v & 0x0F];
        }
        return new String(out);
    }
}