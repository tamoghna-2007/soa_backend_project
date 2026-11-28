package com.cravedash.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;
import org.springframework.http.server.RequestPath;
import org.springframework.web.servlet.function.ServerRequest;
import jakarta.servlet.http.HttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest
class ApiGatewayApplicationTests {

	@Autowired
	private GatewayConfig gatewayConfig;

	@Test
	void contextLoads() {
	}

	@Test
	void couponApiMethodsMatchTheOrderServiceRoute() {
		assertTrue(gatewayConfig.couponServiceRoute().route(request(HttpMethod.GET, "/api/coupons")).isPresent());
		assertTrue(gatewayConfig.couponServiceRoute()
				.route(request(HttpMethod.POST, "/api/coupons/validate")).isPresent());
		assertTrue(gatewayConfig.couponServiceRoute()
				.route(request(HttpMethod.DELETE, "/api/coupons/1")).isPresent());
	}

	private ServerRequest request(HttpMethod method, String path) {
		ServerRequest request = mock(ServerRequest.class);
		HttpServletRequest servletRequest = mock(HttpServletRequest.class);
		RequestPath requestPath = mock(RequestPath.class);
		when(request.method()).thenReturn(method);
		when(request.path()).thenReturn(path);
		when(request.servletRequest()).thenReturn(servletRequest);
		when(request.requestPath()).thenReturn(requestPath);
		when(requestPath.pathWithinApplication()).thenReturn(PathContainer.parsePath(path));
		when(servletRequest.getMethod()).thenReturn(method.name());
		return request;
	}
}
