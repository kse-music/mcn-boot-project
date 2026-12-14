# 更新日志

## [v4.2.0] 未发布

- 升级到 Spring Boot 4.2.0 和 Spring Cloud 2026.0.0，最低 Java 版本保持为 17。
- 升级到 springdoc 3.2.1 和 Swagger Core 3.0.0。显式依赖 `swagger-annotations-jakarta` 的应用请改用 `io.swagger.core.v3:swagger-annotations`，注解包名保持不变。
- 同步 HTTP 调用已迁移到 Spring 原生 `RestClient`。原 `restTemplate` 和 `loadBalancedRestTemplate` Bean 分别改为 `restClient` 和 `loadBalancedRestClient`。原 `RestTemplateBuilderCustomizer` 请改用 Spring Boot 的 `RestClientCustomizer`。MCN 客户端的构建方法由 `.restTemplate(...)` 改为 `.restClient(...)`，详见[同步 HTTP 客户端](./function/autoconfig.md#同步-http-客户端)。
- 通过反向代理部署且依赖 `X-Forwarded-Prefix` 的应用，请检查[转发请求头配置](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.2-Release-Notes#forwarded-headers)。使用 Tomcat 时可设置 `server.request.header.forwarded.strategy=framework` 和 `server.request.header.forwarded.use-prefix=true`，并移除旧的 `server.forward-headers-strategy`。

## [v4.1.0] 2026.7.29
- 升级到 Spring Boot 4.1.0、Spring Cloud 2025.1.2 和 Jackson 3
- 升级 Bouncy Castle 至 1.84，修复相关安全漏洞

## [v3.5.16] 2026.7.21
- 升级到SpringBoot 3.5.16
