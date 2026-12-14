package cn.hiboot.mcn.core.client;

import cn.hiboot.mcn.core.exception.ExceptionKeys;
import cn.hiboot.mcn.core.exception.ServiceException;
import cn.hiboot.mcn.core.model.JsonArray;
import cn.hiboot.mcn.core.model.JsonObject;
import cn.hiboot.mcn.core.model.result.RestResp;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpClientErrorException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RestClientTest {

    private HttpServer server;
    private String baseUrl;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void nativeClientKeepsBaseUrlHeadersVariablesAndGenericBody() {
        server.createContext("/items", exchange -> {
            var headers = exchange.getRequestHeaders();
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (!"POST".equals(exchange.getRequestMethod()) || !"/items/a%20b".equals(exchange.getRequestURI().getRawPath())
                    || !"native".equals(headers.getFirst("X-Client")) || !"request".equals(headers.getFirst("X-Mode"))) {
                respond(exchange, 400, "{}");
                return;
            }
            respond(exchange, 200, "{\"data\":[" + body + "]}");
        });
        var nativeClient = org.springframework.web.client.RestClient.builder()
                .baseUrl(baseUrl).defaultHeader("X-Client", "native").build();
        var client = RestClient.builder().restClient(nativeClient).bodyWrapperClass(RestResp.class)
                .defaultHeaders(headers -> headers.set("X-Mode", "default")).build();
        var result = client.postListMap("/items/{name}", String.class, Integer.class, Map.of("count", 3),
                headers -> headers.set("X-Mode", "request"), Map.of("name", "a b"));
        assertEquals(List.of(Map.of("count", 3)), result);
    }

    @Test
    void defaultConvertersReadMcnNodesAndWrappedLists() {
        server.createContext("/object", exchange -> respond(exchange, 200, "{\"count\":3}"));
        server.createContext("/array", exchange -> respond(exchange, 200, "[1,2]"));
        server.createContext("/list", exchange -> respond(exchange, 200, "{\"data\":[{\"count\":7}]}"));
        var client = RestClient.create();
        assertEquals(3, client.getObject(baseUrl + "/object", JsonObject.class).getInteger("count"));
        assertEquals(2, client.getObject(baseUrl + "/array", JsonArray.class).size());
        assertEquals(7, RestClient.defaults().getList(baseUrl + "/list", JsonObject.class).get(0).getInteger("count"));
    }

    @Test
    void distinguishesEmptyBodyHttpErrorsAndFailedResponses() {
        server.createContext("/empty", exchange -> respond(exchange, 204, ""));
        server.createContext("/missing", exchange -> respond(exchange, 404, "{}"));
        server.createContext("/failed", exchange -> respond(exchange, 200,
                "{\"ActionStatus\":\"FAIL\",\"ErrorInfo\":\"failed\",\"data\":\"partial\"}"));
        var client = RestClient.defaults();
        assertNull(client.postObject(baseUrl + "/empty", String.class, null));
        assertThrows(HttpClientErrorException.NotFound.class, () -> client.getMap(baseUrl + "/missing"));
        String url = baseUrl + "/failed";
        var error = assertThrows(ServiceException.class, () -> client.getObject(url, String.class));
        assertEquals(ExceptionKeys.REMOTE_SERVICE_ERROR, error.getCode());
        assertEquals("failed", error.getMessage());
        var lenient = RestClient.builder().bodyWrapperClass(RestResp.class).failFast(false).build();
        assertEquals("partial", lenient.getObject(url, String.class));
    }

    private void respond(HttpExchange exchange, int status, String body) throws IOException {
        try (exchange) {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
        }
    }
}
