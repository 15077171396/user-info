package com.wxl.backend.config;

import java.nio.file.Path;
import java.nio.file.Paths;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 头像静态资源映射：/files/avatar/** 指向本地存储目录，公开可访问。
 */
@Configuration
public class UploadConfig implements WebMvcConfigurer {

    private final String avatarDir;

    public UploadConfig(@Value("${app.upload.avatar-dir}") String avatarDir) {
        this.avatarDir = avatarDir;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path base = Paths.get(avatarDir).toAbsolutePath().normalize();
        String location = base.toUri().toString();
        if (!location.endsWith("/")) {
            location = location + "/";
        }
        registry.addResourceHandler("/files/avatar/**").addResourceLocations(location);
    }
}
