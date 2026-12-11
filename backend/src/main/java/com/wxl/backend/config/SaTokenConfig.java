package com.wxl.backend.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import com.wxl.backend.service.AccountGuard;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 登录校验：全局拦截，白名单放行注册/登录、健康检查与接口文档。
 * 登录后再校验账号状态，禁用/锁定/删除的账号即使 token 未过期也会被踢出。
 */
@Configuration
public class SaTokenConfig implements WebMvcConfigurer {

    private final AccountGuard accountGuard;

    public SaTokenConfig(AccountGuard accountGuard) {
        this.accountGuard = accountGuard;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handle -> {
                    StpUtil.checkLogin();
                    accountGuard.ensureActive(StpUtil.getLoginIdAsLong());
                }))
                .addPathPatterns("/**")
                .excludePathPatterns(
                        "/api/auth/login",
                        "/api/auth/register",
                        "/api/auth/register/code",
                        "/health",
                        "/error",
                        "/files/**",
                        "/doc.html",
                        "/webjars/**",
                        "/img/**",
                        "/v3/api-docs/**",
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/favicon.ico"
                );
    }
}
