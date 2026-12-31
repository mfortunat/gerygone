package io.github.mfortunat.gerygone.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfortunat.gerygone.GerygoneConfigurationException;
import io.github.mfortunat.gerygone.spring.app.TestApplication;
import io.github.mfortunat.gerygone.spring.broken.BrokenApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest(classes = TestApplication.class)
@AutoConfigureMockMvc
class GerygoneAutoConfigurationTest {

    @Autowired
    MockMvcTester mvc;

    private MvcTestResult post(String json) {
        return mvc.post().uri("/requests").contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    @Test
    void cleansAndPassesOn() {
        assertThat(post("""
                {"name": "Zoë", "comment": "<b>hi</b><script>x</script>", "password": "$\\u200b", "lines": [{"text": "a"}],
                 "metadata": {"k": 1}}""")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"name": "Zoë", "comment": "<b>hi</b>", "password": "$\\u200b", "lines": [{"text": "a"}],
                 "metadata": {"k": 1}}""");
    }

    @Test
    void answersViolationsWithBadRequest() {
        assertThat(post("{\"metadata\": {\"$where\": \"1\"}}")).hasStatus(400);
        assertThat(post("{\"lines\": [{\"text\": \"a\\u200b\"}]}")).hasStatus(400).failure().hasMessageContaining("HIDDEN_CHARS");
    }

    @Test
    void stopsTheApplicationOnAMistake() {
        assertThatThrownBy(() -> SpringApplication.run(BrokenApplication.class, "--spring.main.web-application-type=none"))
                .isInstanceOf(GerygoneConfigurationException.class).hasMessageContaining("needs a reason");
    }

    @Test
    void reportOnlyLetsEverythingThrough() {
        try (var context = SpringApplication.run(
                TestApplication.class, "--gerygone.report-only=true", "--spring.main.web-application-type=none")) {
            var mapper = context.getBean(tools.jackson.databind.json.JsonMapper.class);
            assertThat(mapper.readValue("{\"name\": \"a\\u200b\"}", TestApplication.Request.class).name()).isEqualTo("a​");
        }
    }
}
