package com.cravedash.gateway;

import org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import static org.springframework.cloud.gateway.server.mvc.filter.LoadBalancerFilterFunctions.lb;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;

@Configuration
public class GatewayConfig {

    @Bean
    public RouterFunction<ServerResponse> authServiceRoute() {
        return route("auth-service")
                .GET("/api/auth/**", HandlerFunctions.http())
                .POST("/api/auth/**", HandlerFunctions.http())
                .PUT("/api/auth/**", HandlerFunctions.http())
                .DELETE("/api/auth/**", HandlerFunctions.http())
                .filter(lb("auth-service"))
                .build();
    }

    @Bean
    public RouterFunction<ServerResponse> restaurantServiceRoute() {
        return route("restaurant-service")
                .GET("/api/restaurants/**", HandlerFunctions.http())
                .POST("/api/restaurants/**", HandlerFunctions.http())
                .PUT("/api/restaurants/**", HandlerFunctions.http())
                .DELETE("/api/restaurants/**", HandlerFunctions.http())
                .filter(lb("restaurant-service"))
                .build();
    }

    @Bean
    public RouterFunction<ServerResponse> paymentServiceRoute() {
        return route("payment-service")
                .GET("/api/payments/**", HandlerFunctions.http())
                .POST("/api/payments/**", HandlerFunctions.http())
                .filter(lb("payment-service"))
                .build();
    }

    @Bean
    public RouterFunction<ServerResponse> orderServiceRoute() {
        return route("order-service")
                .GET("/api/orders/**", HandlerFunctions.http())
                .POST("/api/orders/**", HandlerFunctions.http())
                .PUT("/api/orders/**", HandlerFunctions.http())
                .DELETE("/api/orders/**", HandlerFunctions.http())
                .filter(lb("order-service"))
                .build();
    }

    @Bean
    public RouterFunction<ServerResponse> couponServiceRoute() {
        return route("order-coupons")
                .GET("/api/coupons/**", HandlerFunctions.http())
                .POST("/api/coupons/**", HandlerFunctions.http())
                .PUT("/api/coupons/**", HandlerFunctions.http())
                .DELETE("/api/coupons/**", HandlerFunctions.http())
                .filter(lb("order-service"))
                .build();
    }

    @Bean
    public RouterFunction<ServerResponse> notificationServiceRoute() {
        return route("notification-service")
                .GET("/api/notifications/**", HandlerFunctions.http())
                .POST("/api/notifications/**", HandlerFunctions.http())
                .PUT("/api/notifications/**", HandlerFunctions.http())
                .filter(lb("notification-service"))
                .build();
    }
}
