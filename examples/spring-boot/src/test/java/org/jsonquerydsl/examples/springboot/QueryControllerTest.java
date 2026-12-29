package org.jsonquerydsl.examples.springboot;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.util.StreamUtils;

import java.io.InputStream;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 通过 MVC 入口验证 JSON 校验、实际 H2 查询和分页结果。
 */
@SpringBootTest
@AutoConfigureMockMvc
class QueryControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void returnsSecondPageAndTotalBeforePagination() throws Exception {
        try (InputStream input = new ClassPathResource("page.json").getInputStream()) {
            mvc.perform(post("/query").contentType(MediaType.APPLICATION_JSON)
                            .content(StreamUtils.copyToByteArray(input)))
                    .andExpect(status().isOk())
                    .andExpect(content().json("{\"rows\":[{\"id\":4,\"displayName\":\"O'Brien\",\"city\":\"Shanghai\"}],"
                            + "\"pageNum\":2,\"pageSize\":2,\"total\":3}", true));
        }
    }

    @Test
    void bindsQuotedValueAndSkipsOptionalCount() throws Exception {
        String dsl = "{\"table\":\"customer\",\"select\":[\"id\"],\"countMode\":\"NONE\","
                + "\"where\":{\"type\":\"compare\",\"field\":\"displayName\",\"op\":\"eq\",\"value\":\"O'Brien\"}}";

        mvc.perform(post("/query").contentType(MediaType.APPLICATION_JSON).content(dsl))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"rows\":[{\"id\":4}],\"pageNum\":1,\"pageSize\":20}", true));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{",
            "{\"table\":\"customer\",\"table\":\"customer\"}",
            "{\"table\":\"customer\",\"select\":[\"display_name\"]}"
    })
    void rejectsMalformedOrUnknownInput(String dsl) throws Exception {
        mvc.perform(post("/query").contentType(MediaType.APPLICATION_JSON).content(dsl))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("{\"error\":\"Invalid query\"}", true));
    }
}
