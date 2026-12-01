package com.example.campussecondhand.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@Profile("cloud")
public class SpaConfiguration implements WebMvcConfigurer {
    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        for (String path : new String[]{"/", "/login", "/register", "/forgot", "/reset-password",
                "/products", "/browse", "/post", "/drafts", "/messages", "/profile",
                "/products/{id:[0-9]+}", "/admin", "/admin/users", "/admin/products",
                "/admin/orders", "/admin/categories", "/admin/messages", "/reports", "/admin/reports"}) {
            registry.addViewController(path).setViewName("forward:/index.html");
        }
    }
}
