package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.application.auth.AccessTokenIssuer;
import br.project.mywallet.application.dto.FinancialAnalysisRequest;
import br.project.mywallet.application.financialanalysis.FinancialAdviceProvider;
import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.application.user.usecase.UserUseCase;
import br.project.mywallet.domain.model.FinancialAdvice;
import br.project.mywallet.presentation.exception.FinancialAnalysisException;
import br.project.mywallet.support.SecurityIntegrationSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${MYWALLET_TEST_DATABASE_URL}",
        "spring.datasource.username=${MYWALLET_TEST_DATABASE_USER:postgres}",
        "spring.datasource.password=${MYWALLET_TEST_DATABASE_PASSWORD:}",
        "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.enabled=true", "spring.jpa.open-in-view=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MYWALLET_TEST_DATABASE_URL", matches = ".+")
class FinancialReportingPostgresTest extends SecurityIntegrationSupport {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserUseCase users;
    @Autowired AccessTokenIssuer issuer;
    @MockitoBean FinancialCalendar calendar;
    @MockitoBean FinancialAdviceProvider provider;
    String owner;
    JsonNode wallet;
    String yearUuid;
    String monthUuid;

    private String token() {
        var user = users.create(registration(UUID.randomUUID() + "@example.com"));
        return "Bearer " + issuer.issue(user.getUuid()).accessToken();
    }

    @BeforeEach
    void setup() throws Exception {
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2026, 12));
        when(calendar.today()).thenReturn(YearMonth.of(2026, 12).atDay(15));
        when(provider.analyze(any())).thenAnswer(invocation -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive(), "External HTTP must not hold a DB transaction");
            return new FinancialAdvice("Acompanhe seu orçamento.", List.of(), List.of(new FinancialAdvice.Recommendation("Reserva", "Revise os aportes.")));
        });
        owner = token();
        wallet = send(post("/api/wallet"), Map.of("name", "Financial reporting"));
        yearUuid = wallet.get("years").get(0).get("uuid").asText();
        monthUuid = wallet.get("years").get(0).get("months").get(11).get("uuid").asText();
    }

    private JsonNode send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        request.header("Authorization", owner);
        if (body != null) request.contentType("application/json").content(json.writeValueAsString(body));
        var result = json.readTree(mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertNoIds(result);
        return result;
    }

    private void assertNoIds(JsonNode node) {
        assertFalse(node.has("id"));
        node.forEach(this::assertNoIds);
    }

    private void addIncome(String amount, String status) {
        jdbc.update("""
                INSERT INTO transaction (date, description, amount, installments, installment_number, income, bank,
                    payment_method, status, responsible_person, month_id, transaction_type)
                SELECT '2026-12-01', 'Private description', ?::numeric, 1, 1, true, 'NUBANK', 'PIX', ?, 'Private person', id, 'DEBIT'
                FROM month WHERE uuid = ?::uuid
                """, amount, status, monthUuid);
    }

    @Test
    void summaries_ShouldExposeTwelvePeriodsAndRecalculateAtYearBoundaryAndAfterCorrections() throws Exception {
        addIncome("100.00", "UNPAID");
        var year = send(get("/api/wallet-year/{uuid}/balance", yearUuid), null);
        assertEquals(12, year.get("months").size());
        assertEquals(100, year.get("estimated").get("grossIncome").asInt());
        assertEquals(0, year.get("completedActual").get("grossIncome").asInt());
        var month = send(get("/api/month/{uuid}/summary", monthUuid), null);
        assertEquals(100, month.get("planned").get("grossIncome").asInt());
        assertEquals(0, month.get("actual").get("grossIncome").asInt());
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2027, 1));
        assertEquals(0, send(get("/api/wallet-year/{uuid}/balance", yearUuid), null).get("estimated").get("grossIncome").asInt());
        jdbc.update("UPDATE transaction SET status='PAID' WHERE month_id=(SELECT id FROM month WHERE uuid=?::uuid)", monthUuid);
        assertEquals(100, send(get("/api/wallet-year/{uuid}/balance", yearUuid), null).get("completedActual").get("grossIncome").asInt());
    }

    @Test
    void analyze_ShouldCacheInvalidateOnFinancialOrCalendarChangesAndSendOnlyAggregateData() throws Exception {
        addIncome("100.00", "UNPAID");
        var first = send(post("/api/wallet-year/{uuid}/analysis", yearUuid), null);
        assertFalse(first.get("cached").asBoolean());
        var second = send(post("/api/wallet-year/{uuid}/analysis", yearUuid), null);
        assertTrue(second.get("cached").asBoolean());
        assertEquals(first.get("sourceFingerprint"), second.get("sourceFingerprint"));
        verify(provider, times(1)).analyze(any());
        jdbc.update("UPDATE transaction SET status='PAID' WHERE month_id=(SELECT id FROM month WHERE uuid=?::uuid)", monthUuid);
        var changed = send(post("/api/wallet-year/{uuid}/analysis", yearUuid), null);
        assertNotEquals(first.get("sourceFingerprint"), changed.get("sourceFingerprint"));
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2027, 1));
        var nextMonth = send(post("/api/wallet-year/{uuid}/analysis", yearUuid), null);
        assertNotEquals(changed.get("sourceFingerprint"), nextMonth.get("sourceFingerprint"));
        var monthly = send(post("/api/month/{uuid}/analysis", monthUuid), null);
        assertFalse(monthly.get("cached").asBoolean());
        var request = ArgumentCaptor.forClass(FinancialAnalysisRequest.class);
        verify(provider, times(4)).analyze(request.capture());
        assertEquals("MONTH", request.getValue().scope());
        assertEquals(12, request.getValue().month());
        assertEquals(12, request.getValue().months().size());
        String payload = json.writeValueAsString(request.getValue());
        for (String secret : List.of("Private description", "Private person", "NUBANK", monthUuid, yearUuid, "owner", "token")) {
            assertFalse(payload.contains(secret), secret);
        }
        mvc.perform(delete("/api/month/{uuid}", monthUuid).header("Authorization", owner)).andExpect(status().isNoContent());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM financial_analysis a JOIN month m ON m.id=a.month_id WHERE m.uuid=?::uuid", Integer.class, monthUuid));
    }

    @Test
    void endpoints_ShouldRequireBearerAndHideOtherOwnersAndInvalidIdentifiers() throws Exception {
        String foreign = token();
        for (String path : List.of("/api/month/" + monthUuid + "/summary", "/api/wallet-year/" + yearUuid + "/balance")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", foreign)).andExpect(status().isNotFound());
            mvc.perform(get(path.replace(monthUuid, "invalid").replace(yearUuid, "invalid")).header("Authorization", owner)).andExpect(status().isBadRequest());
        }
        for (String path : List.of("/api/month/" + monthUuid + "/analysis", "/api/wallet-year/" + yearUuid + "/analysis")) {
            mvc.perform(post(path)).andExpect(status().isUnauthorized());
            mvc.perform(post(path).header("Authorization", foreign)).andExpect(status().isNotFound());
        }
        verifyNoInteractions(provider);
    }

    @Test
    void analyze_WhenConcurrent_ShouldPersistOneAnalysisPerContextAndCascadeOnDeletion() throws Exception {
        var barrier = new CyclicBarrier(2);
        when(provider.analyze(any())).thenAnswer(invocation -> {
            barrier.await(10, TimeUnit.SECONDS);
            return new FinancialAdvice("Resumo", List.of(), List.of());
        });
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            var one = executor.submit(() -> send(post("/api/wallet-year/{uuid}/analysis", yearUuid), null));
            var two = executor.submit(() -> send(post("/api/wallet-year/{uuid}/analysis", yearUuid), null));
            assertEquals(one.get(15, TimeUnit.SECONDS).get("sourceFingerprint"), two.get(15, TimeUnit.SECONDS).get("sourceFingerprint"));
        } finally { executor.shutdownNow(); }
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM financial_analysis a JOIN wallet_year y ON y.id=a.wallet_year_id WHERE y.uuid=?::uuid", Integer.class, yearUuid));
        mvc.perform(delete("/api/wallet/{uuid}", wallet.get("uuid").asText()).header("Authorization", owner)).andExpect(status().isNoContent());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM financial_analysis WHERE wallet_year_id NOT IN (SELECT id FROM wallet_year)", Integer.class));
    }

    @Test
    void schema_ShouldGeneratePublicIdentityAndEnforceTargetAndCacheUniqueness() {
        String fingerprint = "0".repeat(64);
        jdbc.update("INSERT INTO financial_analysis(month_id, source_fingerprint, generated_at, content) "
                + "SELECT id, ?, now(), '{}' FROM month WHERE uuid=?::uuid", fingerprint, monthUuid);
        UUID analysisUuid = jdbc.queryForObject("SELECT a.uuid FROM financial_analysis a JOIN month m ON m.id=a.month_id "
                + "WHERE m.uuid=?::uuid AND source_fingerprint=?", UUID.class, monthUuid, fingerprint);
        assertNotNull(analysisUuid);
        assertNotEquals(UUID.fromString(monthUuid), analysisUuid);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> jdbc.update(
                "UPDATE financial_analysis SET uuid=NULL WHERE uuid=?", analysisUuid));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO financial_analysis(month_id, source_fingerprint, generated_at, content) "
                + "SELECT id, ?, now(), '{}' FROM month WHERE uuid=?::uuid", fingerprint, monthUuid));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO financial_analysis(source_fingerprint, generated_at, content) VALUES (?, now(), '{}')", fingerprint));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> jdbc.update(
                "UPDATE financial_analysis SET wallet_year_id=(SELECT id FROM wallet_year WHERE uuid=?::uuid) WHERE uuid=?",
                yearUuid, analysisUuid));
        jdbc.update("DELETE FROM financial_analysis WHERE uuid=?", analysisUuid);
    }

    @Test
    void analyze_WhenIntegrationFails_ShouldReturnProblemAndKeepFinancialQueriesAvailable() throws Exception {
        for (var failure : FinancialAnalysisException.Failure.values()) {
            doThrow(new FinancialAnalysisException(failure)).when(provider).analyze(any());
            int status = switch (failure) { case UNAVAILABLE -> 503; case TIMEOUT -> 504; case INVALID_RESPONSE -> 502; };
            mvc.perform(post("/api/month/{uuid}/analysis", monthUuid).header("Authorization", owner))
                    .andExpect(status().is(status)).andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        }
        send(get("/api/month/{uuid}/summary", monthUuid), null);
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM financial_analysis a JOIN month m ON m.id=a.month_id WHERE m.uuid=?::uuid", Integer.class, monthUuid));
    }
}
