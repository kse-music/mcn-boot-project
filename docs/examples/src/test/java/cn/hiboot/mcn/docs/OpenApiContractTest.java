package cn.hiboot.mcn.docs;

import cn.hiboot.mcn.autoconfigure.web.filter.special.ParamProcessorProperties;
import cn.hiboot.mcn.core.model.result.RestResp;
import cn.hiboot.mcn.core.util.JacksonUtils;
import cn.hiboot.mcn.core.util.SpringBeanUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.cloud.configuration.CompatibilityVerifierAutoConfiguration;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OpenApiContractTest {

    @Test
    void servletApplicationPublishesMcnResponseAndOpenApi(@TempDir Path tempDir) throws ReflectiveOperationException {
        // MCN keeps these values across application contexts in the same test JVM.
        var contextField = SpringBeanUtils.class.getDeclaredField("context");
        contextField.setAccessible(true);
        var previousContext = contextField.get(null);
        var previousMapper = JacksonUtils.getObjectMapper();
        String previousRule = ParamProcessorProperties.globalRule;
        try (var context = SpringApplication.run(DemoController.class,
                "--server.address=127.0.0.1", "--server.port=0", "--server.tomcat.basedir=" + tempDir,
                "--logging.file.name=", "--swagger.enabled=true", "--swagger.title=Demo API",
                "--swagger.version=1.0.0", "--swagger.header.authorization=true")) {
            assertNotNull(context.getBean(CompatibilityVerifierAutoConfiguration.class));
            String port = context.getEnvironment().getRequiredProperty("local.server.port");
            RestClient client = RestClient.create("http://127.0.0.1:" + port);
            JsonNode response = client.get().uri("/demo").retrieve().body(JsonNode.class);
            assertEquals("demo", response.at("/data/0").asString());
            JsonNode document = client.get().uri("/v3/api-docs").retrieve().body(JsonNode.class);
            assertEquals("Demo API", document.at("/info/title").asString());
            assertEquals("bearer", document.at("/components/securitySchemes/Authorization/scheme").asString());
            assertTrue(document.at("/paths/~1demo/get/responses/200").isObject());
        } finally {
            ParamProcessorProperties.globalRule = previousRule;
            JacksonUtils.setObjectMapper(previousMapper);
            contextField.set(null, previousContext);
        }
    }

    @RestController
    @EnableAutoConfiguration
    static class DemoController {

        @GetMapping("/demo")
        RestResp<List<String>> demo() {
            return ResponseExamples.page();
        }
    }
}
