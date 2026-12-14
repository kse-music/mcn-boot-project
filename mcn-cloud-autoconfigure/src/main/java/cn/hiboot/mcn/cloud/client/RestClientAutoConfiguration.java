package cn.hiboot.mcn.cloud.client;

import io.netty.channel.ChannelOption;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.cloud.client.loadbalancer.DeferringLoadBalancerInterceptor;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.cloud.client.loadbalancer.reactive.DeferringLoadBalancerExchangeFilterFunction;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.client.RestClient;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

/**
 * RestClientAutoConfiguration
 *
 * @author DingHao
 * @since 2023/1/3 14:58
 */
@AutoConfiguration(afterName = {
        "org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration",
        "org.springframework.cloud.client.loadbalancer.LoadBalancerAutoConfiguration",
        "org.springframework.cloud.client.loadbalancer.reactive.LoadBalancerBeanPostProcessorAutoConfiguration"
})
@EnableConfigurationProperties(RestClientProperties.class)
public class RestClientAutoConfiguration {

    @ConditionalOnClass({RestClient.class, ClientHttpRequestFactoryBuilder.class})
    @ConditionalOnBean({RestClient.Builder.class, ClientHttpRequestFactoryBuilder.class, HttpClientSettings.class})
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @Import(ServletClientConfiguration.LoadBalancedClientConfiguration.class)
    static class ServletClientConfiguration {

        private final RestClient.Builder builder;

        ServletClientConfiguration(RestClient.Builder builder, ClientHttpRequestFactoryBuilder<?> factoryBuilder,
                                   HttpClientSettings settings, RestClientProperties properties) {
            var clientSettings = settings.withTimeouts(properties.getConnectTimeout(), properties.getReadTimeout());
            this.builder = builder.clone().requestFactory(factoryBuilder.build(clientSettings));
        }

        @Bean
        @ConditionalOnMissingBean(name = "restClient")
        RestClient restClient() {
            return builder.build();
        }

        @ConditionalOnClass(DeferringLoadBalancerInterceptor.class)
        @ConditionalOnBean(DeferringLoadBalancerInterceptor.class)
        static class LoadBalancedClientConfiguration {

            @Bean(defaultCandidate = false)
            @LoadBalanced
            @ConditionalOnMissingBean(name = "loadBalancedRestClient")
            RestClient loadBalancedRestClient(ServletClientConfiguration clients,
                                              DeferringLoadBalancerInterceptor interceptor) {
                return clients.builder.clone().requestInterceptor(interceptor).build();
            }

        }

    }

    @ConditionalOnClass(WebClient.class)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.REACTIVE)
    @Import(ReactiveClientConfiguration.LoadBalancedClientConfiguration.class)
    static class ReactiveClientConfiguration {

        @Bean
        @ConditionalOnMissingBean
        WebClient.Builder webClientBuilder() {
            return WebClient.builder();
        }

        @Bean
        @ConditionalOnMissingBean(name = "webClient")
        WebClient webClient(WebClient.Builder webClientBuilder, RestClientProperties properties) {
            return webClient0(webClientBuilder, properties);
        }

        private static WebClient webClient0(WebClient.Builder builder, RestClientProperties properties) {
            HttpClient httpClient = HttpClient.create().responseTimeout(properties.getReadTimeout())
                    .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) properties.getConnectTimeout().toMillis());
            ReactorClientHttpConnector connector = new ReactorClientHttpConnector(httpClient);
            return builder.clientConnector(connector).build();
        }

        @ConditionalOnBean(DeferringLoadBalancerExchangeFilterFunction.class)
        static class LoadBalancedClientConfiguration {

            @Bean
            @ConditionalOnMissingBean(name = "loadBalancedWebClient")
            WebClient loadBalancedWebClient(WebClient.Builder webClientBuilder, RestClientProperties properties, DeferringLoadBalancerExchangeFilterFunction exchangeFilterFunction) {
                webClientBuilder.filter(exchangeFilterFunction);
                return webClient0(webClientBuilder, properties);
            }

        }

    }

}
