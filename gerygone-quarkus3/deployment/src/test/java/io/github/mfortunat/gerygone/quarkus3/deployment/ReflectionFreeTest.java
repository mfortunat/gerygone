package io.github.mfortunat.gerygone.quarkus3.deployment;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import io.quarkus.test.QuarkusExtensionTest;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Quarkus can generate its own deserialisers at build time. The policies must hold there too. */
class ReflectionFreeTest {

    @RegisterExtension
    static final QuarkusExtensionTest APP = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(EchoResource.class, EchoResource.Request.class, EchoResource.Line.class,
                    EchoResource.Small.class, EchoResource.Tiny.class, EchoResource.Bean.class))
            .overrideConfigKey("quarkus.http.test-port", "0")
            .overrideConfigKey("quarkus.rest.jackson.optimization.enable-reflection-free-serializers", "true");

    private static ValidatableResponse post(String path, String json) {
        return given().contentType("application/json").body(json).post(path).then();
    }

    @Test
    void cleansAndPassesOn() {
        post("/requests", """
                {"name": "a", "comment": "<b>hi</b><script>x</script>", "password": "$\\u200b", "lines": [{"text": "a"}],
                 "metadata": {"k": 1}}""").statusCode(200)
                .body("name", equalTo("a"), "comment", equalTo("<b>hi</b>"), "password", equalTo("$\u200B"),
                        "lines[0].text", equalTo("a"), "metadata.k", equalTo(1));
    }

    @Test
    void answersViolationsWithBadRequest() {
        post("/requests", "{\"metadata\": {\"$where\": \"1\"}}").statusCode(400);
        post("/requests", "{\"lines\": [{\"text\": \"a\\u200b\"}]}").statusCode(400);
        post("/requests", "{\"name\": \"a\\u200b\"}").statusCode(400);
    }

    @Test
    void coversSmallRecords() {
        post("/tiny", "{\"text\": \"a\"}").statusCode(200).body("text", equalTo("a"));
        post("/tiny", "{\"text\": \"a\\u200b\"}").statusCode(400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/beans", "/small"})
    void coversClassesAndRecords(String path) {
        post(path, "{\"text\": \"a\", \"raw\": \"a\\u200b\", \"line\": {\"text\": \"b\"}}").statusCode(200)
                .body("text", equalTo("a"), "raw", equalTo("a\u200B"), "line.text", equalTo("b"));
        post(path, "{\"text\": \"a\\u200b\"}").statusCode(400);
        post(path, "{\"line\": {\"text\": \"a\\u200b\"}}").statusCode(400);
    }

    /** Without this, the tests above could pass because Quarkus fell back to the ordinary deserialisers, as it does for records. */
    @ParameterizedTest
    @ValueSource(classes = EchoResource.Bean.class)
    void quarkusGeneratedDeserialisers(Class<?> type) throws ClassNotFoundException {
        Class.forName(type.getName() + "$quarkusjacksondeserializer", false, Thread.currentThread().getContextClassLoader());
    }
}
