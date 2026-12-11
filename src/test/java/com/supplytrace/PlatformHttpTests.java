package com.supplytrace;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
class PlatformHttpTests {
    @Value("${local.server.port}") int port;
    @Autowired ApplicationContext context;
    private HttpResponse<String> get(String path) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:"+port+path)).header("Accept","application/json").GET().build(),HttpResponse.BodyHandlers.ofString());
    }
    @Test void openApiIsPublicAndDescribesBearerSecurity() throws Exception {
        var response=get("/v3/api-docs");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("bearerAuth");
    }
    @Test void swaggerAssetsArePublic() throws Exception { assertThat(get("/swagger-ui/index.html").statusCode()).isEqualTo(200); }
    @Test void privatePathsFailClosedWithProblemDetail() throws Exception {
        var response=get("/api/v1/private");
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("content-type").orElse("")).contains("application/problem+json");
        assertThat(response.body()).doesNotContain("stackTrace","password");
    }
    @Test void boundaryIndexIsLoadedAtStartup() { assertThat(context.containsBean("provinceIndex")).isTrue(); }
}
