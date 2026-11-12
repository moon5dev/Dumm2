package dev.moon5.dumm2.mes;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class MesFlowTest {
    private static final String PLANS = "/api/mes/control-plans";

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Test
    void sharedRoutingProducesDifferentSpecsAndDraftCannotBePrinted() throws Exception {
        var response = mvc.perform(get(PLANS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("DRAFT"))
                .andExpect(jsonPath("$[1].routingCode").value("RT-FAN"))
                .andExpect(jsonPath("$[2].routingCode").value("RT-FAN"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        var plans = json.readTree(response);

        mvc.perform(get(PLANS + "/" + plans.get(0).path("id").asLong() + "/run-sheet"))
                .andExpect(status().isConflict());
        mvc.perform(get(PLANS + "/" + plans.get(1).path("id").asLong() + "/run-sheet"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.steps[0].number").value(10))
                .andExpect(jsonPath("$.steps[2].number").value(30))
                .andExpect(jsonPath("$.steps[2].points[0].lower").value(0.30));
        mvc.perform(get(PLANS + "/" + plans.get(2).path("id").asLong() + "/run-sheet"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.steps[2].points[0].lower").value(0.40));
    }
}
