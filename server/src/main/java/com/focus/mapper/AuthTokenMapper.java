package com.focus.mapper;

import com.focus.entity.AuthToken;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 令牌表只有单表简单操作，直接用注解 SQL，不再新增 XML。 */
public interface AuthTokenMapper {

    @Insert("INSERT INTO auth_token (user_id, token, expires_at) VALUES (#{userId}, #{token}, #{expiresAt})")
    int insert(AuthToken token);

    @Select("SELECT * FROM auth_token WHERE token = #{token} AND expires_at > NOW(6)")
    AuthToken selectValid(@Param("token") String token);

    @Update("UPDATE auth_token SET last_used_at = NOW(6) WHERE id = #{id}")
    int touch(@Param("id") Long id);

    @Delete("DELETE FROM auth_token WHERE token = #{token}")
    int deleteByToken(@Param("token") String token);

    @Delete("DELETE FROM auth_token WHERE user_id = #{userId} AND expires_at <= NOW(6)")
    int purgeExpired(@Param("userId") Long userId);
}