package cn.hiboot.mcn.cloud.client;

import cn.hiboot.mcn.cloud.security.token.TokenResolver;
import cn.hiboot.mcn.cloud.security.token.TokenResolverAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.imperative.ImperativeHttpClientAutoConfiguration;
import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.cloud.client.loadbalancer.BlockingLoadBalancerInterceptor;
import org.springframework.cloud.client.loadbalancer.DeferringLoadBalancerInterceptor;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RestClientAutoConfigurationTest {

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(HttpClientAutoConfiguration.class,
                    ImperativeHttpClientAutoConfiguration.class,
                    org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration.class,
                    RestClientAutoConfiguration.class, TokenResolverAutoConfiguration.class));

    @Test
    void directClientAppliesTimeoutsAndBootCustomizationAndCachesSuccessfulLogin() {
        var requests = new ArrayList<MockClientHttpRequest>();
        runner.withPropertyValues("token.service=127.0.0.1:8000", "rest.client.connect-timeout=2s", "rest.client.read-timeout=7s")
                .withBean(RestClientCustomizer.class, () -> builder -> builder.defaultHeader("X-Client", "customized"))
                .withBean(ClientHttpRequestFactoryBuilder.class, () -> settings -> (uri, method) -> {
                    assertEquals(Duration.ofSeconds(2), settings.connectTimeout());
                    assertEquals(Duration.ofSeconds(7), settings.readTimeout());
                    var request = new MockClientHttpRequest(method, uri);
                    requests.add(request);
                    request.setResponse(json("{\"data\":{\"admin\":true}}"));
                    return request;
                })
                .run(context -> {
                    assertFalse(context.containsBean("loadBalancedRestClient"));
                    var resolver = context.getBean(TokenResolver.class);
                    var login = resolver.apply("a/b c");
                    assertTrue(login.isAdmin());
                    assertSame(login, resolver.apply("a/b c"));
                    assertEquals(1, requests.size());
                    var request = requests.get(0);
                    assertEquals(HttpMethod.GET, request.getMethod());
                    assertEquals("http://127.0.0.1:8000/sso/login/a%2Fb%20c", request.getURI().toString());
                    assertEquals("customized", request.getHeaders().getFirst("X-Client"));
                });
    }

    @Test
    void serviceNameUsesCloudLoadBalancerAndRejectsFailedLogin() {
        var routes = new ArrayList<String>();
        runner.withPropertyValues("token.service=login-service")
                .withBean(DeferringLoadBalancerInterceptor.class)
                .withBean(BlockingLoadBalancerInterceptor.class, () -> (request, body, execution) -> {
                    routes.add(request.getURI().getHost());
                    return routes.size() == 1 ? json("{\"ActionStatus\":\"FAIL\",\"data\":{\"admin\":true}}")
                            : json("{\"data\":{\"admin\":false}}");
                })
                .withBean(ClientHttpRequestFactoryBuilder.class, () -> settings -> (uri, method) -> {
                    assertEquals("127.0.0.1", uri.getHost());
                    var request = new MockClientHttpRequest(method, uri);
                    request.setResponse(json("{\"direct\":true}"));
                    return request;
                })
                .run(context -> {
                    var direct = context.getBean(RestClient.class);
                    assertSame(context.getBean("restClient"), direct);
                    assertEquals("{\"direct\":true}", direct.get().uri("http://127.0.0.1/").retrieve().body(String.class));
                    var resolver = context.getBean(TokenResolver.class);
                    assertNull(resolver.apply("retry"));
                    assertFalse(resolver.apply("retry").isAdmin());
                    assertEquals(List.of("login-service", "login-service"), routes);
                });
    }

    @Test
    void namedApplicationClientsTakePrecedenceOverDefaults() {
        var direct = RestClient.create();
        var balanced = RestClient.create();
        runner.withPropertyValues("token.service=login-service")
                .withBean("restClient", RestClient.class, () -> direct)
                .withBean("loadBalancedRestClient", RestClient.class, () -> balanced)
                .withBean(DeferringLoadBalancerInterceptor.class)
                .run(context -> {
                    assertSame(direct, context.getBean("restClient"));
                    assertSame(balanced, context.getBean("loadBalancedRestClient"));
                });
    }

    private static MockClientHttpResponse json(String body) {
        var response = new MockClientHttpResponse(body.getBytes(StandardCharsets.UTF_8), 200);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return response;
    }
}
