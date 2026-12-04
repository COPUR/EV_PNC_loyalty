package com.evpnc.loyalty;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = LoyaltyController.class)
@Import({LoyaltyLedgerService.class, LoyaltyExceptionHandler.class})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class LoyaltyControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LoyaltyLedgerService loyaltyLedgerService;

    @Test
    void returnsAvailableNonExpiredBalance() throws Exception {
        Instant future = Instant.now().plusSeconds(3600);
        Instant past = Instant.now().minusSeconds(60);
        loyaltyLedgerService.earnPoints("acc-100", "lot-expired", 500, past);
        loyaltyLedgerService.earnPoints("acc-100", "lot-active", 250, future);

        mockMvc.perform(get("/v1/loyalty/accounts/acc-100/balance"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.accountId", is("acc-100")))
                .andExpect(jsonPath("$.availablePoints", is(250)));
    }

    @Test
    void redeemsIdempotentlyAndRejectsConflictingPayloadWithRfc9457ProblemDetails() throws Exception {
        loyaltyLedgerService.earnPoints("acc-200", "lot-1", 300, Instant.now().plusSeconds(3600));

        mockMvc.perform(post("/v1/loyalty/accounts/acc-200/redemptions")
                        .header("Idempotency-Key", "idem-abc-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"points\":120}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId", is("acc-200")))
                .andExpect(jsonPath("$.idempotencyKey", is("idem-abc-1")))
                .andExpect(jsonPath("$.requestedPoints", is(120)))
                .andExpect(jsonPath("$.redeemedPoints", is(120)))
                .andExpect(jsonPath("$.remainingBalance", is(180)));

        mockMvc.perform(post("/v1/loyalty/accounts/acc-200/redemptions")
                        .header("Idempotency-Key", "idem-abc-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"points\":120}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.redeemedPoints", is(120)))
                .andExpect(jsonPath("$.remainingBalance", is(180)));

        mockMvc.perform(post("/v1/loyalty/accounts/acc-200/redemptions")
                        .header("Idempotency-Key", "idem-abc-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"points\":50}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status", is(409)))
                .andExpect(jsonPath("$.code", is("idempotency_conflict")));
    }

    @Test
    void rejectsMissingOrBlankIdempotencyKeyAndInvalidPointsWithProblemDetails() throws Exception {
        mockMvc.perform(post("/v1/loyalty/accounts/acc-300/redemptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"points\":10}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.code", is("missing_idempotency_key")));

        mockMvc.perform(post("/v1/loyalty/accounts/acc-300/redemptions")
                        .header("Idempotency-Key", "   ")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"points\":10}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.code", is("invalid_request")));

        mockMvc.perform(post("/v1/loyalty/accounts/acc-300/redemptions")
                        .header("Idempotency-Key", "idem-bad-pts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"points\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.code", is("validation_error")));

        mockMvc.perform(post("/v1/loyalty/accounts/acc-300/redemptions")
                        .header("Idempotency-Key", "idem-bad-json")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad-json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.code", is("malformed_request")));
    }

    @Test
    void enforcesFailClosedOptInGateAndRequiresExplicitBoolean() throws Exception {
        mockMvc.perform(put("/v1/loyalty/profiles/drv-77/opt-in")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.code", is("validation_error")));

        mockMvc.perform(put("/v1/loyalty/profiles/drv-77/opt-in")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optedIn\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driverRef", is("drv-77")))
                .andExpect(jsonPath("$.optedIn", is(true)))
                .andExpect(jsonPath("$.profilingAllowed", is(true)));

        mockMvc.perform(put("/v1/loyalty/profiles/drv-77/opt-in")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optedIn\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driverRef", is("drv-77")))
                .andExpect(jsonPath("$.optedIn", is(false)))
                .andExpect(jsonPath("$.profilingAllowed", is(false)))
                .andExpect(jsonPath("$.signalCount", is(0)));
    }

    @Test
    void rejectsBlankPathIdentifiersWithRfc9457ValidationProblemDetails() throws Exception {
        mockMvc.perform(get("/v1/loyalty/accounts/   /balance"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.code", is("validation_error")));

        mockMvc.perform(put("/v1/loyalty/profiles/   /opt-in")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optedIn\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.code", is("validation_error")));
    }
}
