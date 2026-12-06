package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.application.auth.AccessTokenIssuer;
import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.application.user.usecase.UserUseCase;
import br.project.mywallet.support.SecurityIntegrationSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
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
class CreditCardPostgresTest extends SecurityIntegrationSupport {
    @Autowired br.project.mywallet.application.creditcard.usecase.CreditCardInvoiceProcessor invoiceProcessor;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserUseCase users;
    @Autowired AccessTokenIssuer issuer;
    @MockitoBean FinancialCalendar calendar;
    String owner;
    String other;
    String wallet;
    String december;

    @BeforeEach
    void setUp() throws Exception {
        when(calendar.currentMonth()).thenReturn(YearMonth.of(2026, 12));
        when(calendar.today()).thenReturn(YearMonth.of(2026, 12).atDay(1));
        owner = token();
        other = token();
        var result = send(post("/api/wallet"), Map.of("name", "Credit tests"));
        wallet = result.get("uuid").asText();
        december = result.get("years").get(0).get("months").get(11).get("uuid").asText();
    }

    private JsonNode findOrCreateMonth(String walletUuid, String name, int year) throws Exception {
        String normalized = br.project.mywallet.domain.model.Month.normalizeName(name);
        var wallet = send(get("/api/wallet/{uuid}", walletUuid), null);
        for (JsonNode month : wallet.get("months")) {
            if (month.get("name").asText().equals(normalized) && month.get("year").asInt() == year) return month;
        }
        return send(post("/api/month"), Map.of("name", name, "year", year, "wallet", Map.of("uuid", walletUuid)));
    }

    private String token() {
        return "Bearer " + issuer.issue(users.create(registration(UUID.randomUUID() + "@example.com")).getUuid()).accessToken();
    }

    private JsonNode send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        request.header("Authorization", owner);
        if (body != null) request.contentType("application/json").content(json.writeValueAsString(body));
        var response = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse();
        var result = json.readTree(response.getContentAsString());
        assertNoInternalIds(result);
        return result;
    }

    private void assertNoInternalIds(JsonNode node) {
        assertFalse(node.has("id"), node.toString());
        node.forEach(this::assertNoInternalIds);
    }

    private Map<String, Object> cardBody() {
        return new HashMap<>(Map.of("name", "Personal card", "bank", "NUBANK", "paymentDay", 31,
                "creditLimit", new BigDecimal("1000.00"),
                "wallet", Map.of("uuid", wallet), "uuid", UUID.randomUUID().toString()));
    }

    private Map<String, Object> purchase(String card) {
        return new HashMap<>(Map.ofEntries(
                Map.entry("creditCardUuid", card), Map.entry("date", "2026-12-31"),
                Map.entry("description", "Grocery"), Map.entry("amount", new BigDecimal("120.10")),
                Map.entry("installments", 1), Map.entry("income", false), Map.entry("bank", "NUBANK"),
                Map.entry("paymentMethod", "CARD"), Map.entry("status", "UNPAID"),
                Map.entry("responsiblePerson", "Ana"), Map.entry("transactionType", "CREDIT"),
                Map.entry("month", Map.of("uuid", december))));
    }

    @Test
    void monthBalance_ShouldCountCreditNowAndDeductItExactlyOnceNextMonthRegardlessOfSettlement() throws Exception {
        var body = cardBody();
        body.put("paymentDay", 10);
        String card = send(post("/api/credit-card"), body).get("uuid").asText();
        var item = purchase(card);
        item.put("date", "2026-12-04");
        send(post("/api/transaction"), item);
        int monthCount = jdbc.queryForObject("SELECT count(*) FROM month WHERE wallet_id=(SELECT id FROM wallet WHERE uuid=?::uuid)",
                Integer.class, wallet);
        var decemberBalance = send(get("/api/month/" + december + "/balance"), null);
        assertEquals(0, decemberBalance.get("availableBalance").asDouble());
        assertEquals(120.10, decemberBalance.get("creditExpenseTotal").asDouble());
        assertEquals(120.10, decemberBalance.get("expenseTotal").asDouble());
        assertEquals(-120.10, decemberBalance.get("nextMonth").get("projectedBalance").asDouble());
        assertEquals(2027, decemberBalance.get("nextMonth").get("year").asInt());
        assertEquals(monthCount, jdbc.queryForObject("SELECT count(*) FROM month WHERE wallet_id=(SELECT id FROM wallet WHERE uuid=?::uuid)",
                Integer.class, wallet));

        var january = findOrCreateMonth(wallet, "JANUARY", 2027)
                .get("uuid").asText();
        var salary = new HashMap<>(item);
        salary.remove("creditCardUuid");
        salary.put("date", "2027-01-01");
        salary.put("description", "Salary");
        salary.put("income", true);
        salary.put("transactionType", "DEBIT");
        salary.put("paymentMethod", "PIX");
        salary.put("month", Map.of("uuid", january));
        salary.put("amount", new BigDecimal("4000.00"));
        var savedSalary = send(post("/api/transaction"), salary);
        var pending = send(get("/api/month/" + january + "/balance"), null);
        assertEquals(3879.90, pending.get("availableBalance").asDouble());
        assertEquals(0, pending.get("creditExpenseTotal").asDouble());
        assertEquals(120.10, pending.get("debitExpenseTotal").asDouble());
        assertEquals(3879.90, send(get("/api/month/" + december + "/balance"), null)
                .get("nextMonth").get("projectedBalance").asDouble());

        salary.put("status", "PAID");
        send(put("/api/transaction/" + savedSalary.get("uuid").asText()), salary);
        when(calendar.today()).thenReturn(java.time.LocalDate.of(2027, 1, 4));
        send(put("/api/credit-card/" + card + "/invoice/payment?year=2027&month=1"), Map.of("status", "PAID"));
        var paid = send(get("/api/month/" + january + "/balance"), null);
        assertEquals(3879.90, paid.get("availableBalance").asDouble());
        assertEquals(120.10, paid.get("debitExpenseTotal").asDouble());
        assertEquals(120.10, paid.get("expenseTotal").asDouble());
        send(put("/api/credit-card/" + card + "/invoice/payment?year=2027&month=1"), Map.of("status", "UNPAID"));
        assertEquals(3879.90, send(get("/api/month/" + january + "/balance"), null).get("availableBalance").asDouble());
        mvc.perform(get("/api/month/" + january + "/balance").header("Authorization", other))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/month/" + january + "/balance")).andExpect(status().isUnauthorized());
    }

    @Test
    void invoice_ShouldBillNextMonthAndReflectPurchaseEditsAndDeletionWithoutDuplicatingTransactions() throws Exception {
        var body = cardBody();
        body.put("transactions", List.of(Map.of("description", "Ignored child")));
        body.put("closingDaysBeforePayment", 99);
        var card = send(post("/api/credit-card"), body);
        assertNotEquals(body.get("uuid"), card.get("uuid").asText());
        assertEquals(0, card.get("transactions").size());
        assertEquals(7, card.get("closingDaysBeforePayment").asInt());
        assertEquals(1000.0, card.get("availableLimit").asDouble());
        String uuid = card.get("uuid").asText();
        var item = purchase(uuid);
        var created = send(post("/api/transaction"), item);
        String transactionUuid = created.get("uuid").asText();
        var decemberInvoice = send(get("/api/credit-card/" + uuid + "/invoice?year=2026&month=12"), null);
        assertEquals(0, decemberInvoice.get("transactions").size());
        var invoice = send(get("/api/credit-card/" + uuid + "/invoice?year=2027&month=1"), null);
        assertEquals("Personal card", invoice.get("cardName").asText());
        assertEquals("2027-01-31", invoice.get("paymentDate").asText());
        assertEquals("2026-12-25", invoice.get("periodStart").asText());
        assertEquals("2027-01-24", invoice.get("closingDate").asText());
        assertEquals(new BigDecimal("120.10"), invoice.get("total").decimalValue().setScale(2));
        assertEquals(transactionUuid, invoice.get("transactions").get(0).get("uuid").asText());
        var january = findOrCreateMonth(wallet, "JANUARY", 2027);
        assertEquals(0, january.get("transactions").size());
        var invoices = send(get("/api/month/" + january.get("uuid").asText() + "/credit-card-invoices"), null);
        assertEquals(1, invoices.size());
        assertEquals(1, send(get("/api/credit-card/" + uuid), null).get("transactions").size());
        item.put("amount", new BigDecimal("130.20"));
        assertEquals(transactionUuid, send(put("/api/transaction/" + transactionUuid), item).get("uuid").asText());
        assertEquals(130.20, send(get("/api/credit-card/" + uuid + "/invoice?year=2027&month=1"), null).get("total").asDouble());
        mvc.perform(delete("/api/transaction/" + transactionUuid).header("Authorization", owner)).andExpect(status().isNoContent());
        assertEquals(0, send(get("/api/credit-card/" + uuid + "/invoice?year=2027&month=1"), null).get("transactions").size());
        mvc.perform(delete("/api/wallet/" + wallet).header("Authorization", owner)).andExpect(status().isNoContent());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM credit_card WHERE uuid=?::uuid", Integer.class, uuid));
    }

    @Test
    void endpoints_ShouldEnforceAuthenticationOwnershipAndInputValidation() throws Exception {
        var card = send(post("/api/credit-card"), cardBody()).get("uuid").asText();
        mvc.perform(get("/api/credit-card/" + card)).andExpect(status().isUnauthorized());
        for (String path : List.of("/api/credit-card/" + card,
                "/api/credit-card/" + card + "/invoice?year=2027&month=1",
                "/api/credit-card?walletUuid=" + wallet,
                "/api/month/" + december + "/credit-card-invoices")) {
            mvc.perform(get(path).header("Authorization", other)).andExpect(status().isNotFound());
        }
        mvc.perform(post("/api/credit-card").header("Authorization", other).contentType("application/json")
                .content(json.writeValueAsString(cardBody()))).andExpect(status().isNotFound());
        mvc.perform(get("/api/credit-card/invalid").header("Authorization", owner)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/credit-card/" + UUID.randomUUID()).header("Authorization", owner)).andExpect(status().isNotFound());
        mvc.perform(get("/api/credit-card/" + card + "/invoice?year=2027&month=13").header("Authorization", owner))
                .andExpect(status().isBadRequest());
        var invalid = cardBody();
        invalid.put("paymentDay", 32);
        mvc.perform(post("/api/credit-card").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(invalid))).andExpect(status().isBadRequest());
        var otherWallet = send(post("/api/wallet"), Map.of("name", "Other wallet"));
        var item = purchase(card);
        item.put("month", Map.of("uuid", otherWallet.get("years").get(0).get("months").get(11).get("uuid").asText()));
        mvc.perform(post("/api/transaction").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(item))).andExpect(status().isBadRequest());
        var otherCardBody = cardBody();
        otherCardBody.put("wallet", Map.of("uuid", otherWallet.get("uuid").asText()));
        String ownCard = send(post("/api/credit-card"), otherCardBody).get("uuid").asText();
        // The second user cannot reference the first user's card from their own month.
        var otherUserWallet = mvc.perform(post("/api/wallet").header("Authorization", other).contentType("application/json")
                .content("{\"name\":\"Foreign wallet\"}")).andExpect(status().isOk()).andReturn().getResponse();
        String otherMonth = json.readTree(otherUserWallet.getContentAsString()).get("years").get(0).get("months").get(11).get("uuid").asText();
        item.put("month", Map.of("uuid", otherMonth));
        item.put("creditCardUuid", ownCard);
        mvc.perform(post("/api/transaction").header("Authorization", other).contentType("application/json")
                .content(json.writeValueAsString(item))).andExpect(status().isNotFound());
    }

    @Test
    void deleteMonthAndWallet_ShouldCascadePurchasesAndPreserveCardUntilWalletIsDeleted() throws Exception {
        String card = send(post("/api/credit-card"), cardBody()).get("uuid").asText();
        send(post("/api/transaction"), purchase(card));
        mvc.perform(delete("/api/month/" + december).header("Authorization", owner)).andExpect(status().isNoContent());
        assertEquals(0, send(get("/api/credit-card/" + card), null).get("transactions").size());
        december = findOrCreateMonth(wallet, "DECEMBER", 2026).get("uuid").asText();
        send(post("/api/transaction"), purchase(card));
        mvc.perform(delete("/api/wallet/" + wallet).header("Authorization", owner)).andExpect(status().isNoContent());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM credit_card WHERE uuid=?::uuid", Integer.class, card));
    }

    @Test
    void wallet_ShouldLoadMultipleCreditCardsWithoutCyclesAndCascadeDeletionWithPurchases() throws Exception {
        var first = send(post("/api/credit-card"), cardBody());
        var body = cardBody();
        body.put("name", "Second card");
        var second = send(post("/api/credit-card"), body);
        send(post("/api/transaction"), purchase(first.get("uuid").asText()));
        var result = send(get("/api/wallet/" + wallet), null);
        assertEquals(2, result.get("creditCards").size());
        var actual = new HashSet<String>();
        for (var card : result.get("creditCards")) {
            actual.add(card.get("uuid").asText());
            assertEquals(wallet, card.get("wallet").get("uuid").asText());
            assertTrue(card.get("wallet").get("creditCards").isNull());
        }
        assertEquals(Set.of(first.get("uuid").asText(), second.get("uuid").asText()), actual);
        // Wallet writes must not create nested cards.
        send(put("/api/wallet/" + wallet), Map.of("name", "Updated wallet",
                "creditCards", List.of(Map.of("name", "Ignored card"))));
        assertEquals(2, send(get("/api/wallet/" + wallet), null).get("creditCards").size());
        mvc.perform(delete("/api/wallet/" + wallet).header("Authorization", owner)).andExpect(status().isNoContent());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM credit_card WHERE uuid IN (?::uuid,?::uuid)",
                Integer.class, first.get("uuid").asText(), second.get("uuid").asText()));
    }

    @Test
    void invoice_ShouldUseClosingDayAndCarryPurchasesAfterClosingIntoFollowingInvoice() throws Exception {
        var cardBody = cardBody();
        cardBody.put("paymentDay", 10);
        String card = send(post("/api/credit-card"), cardBody).get("uuid").asText();
        String january = findOrCreateMonth(wallet, "JANUARY", 2027).get("uuid").asText();
        for (var entry : Map.of("2026-12-03", "100.00", "2026-12-04", "10.10",
                "2027-01-03", "20.20", "2027-01-04", "500.00").entrySet()) {
            var purchase = purchase(card);
            purchase.put("date", entry.getKey());
            purchase.put("amount", new BigDecimal(entry.getValue()));
            purchase.put("month", Map.of("uuid", entry.getKey().startsWith("2026") ? december : january));
            send(post("/api/transaction"), purchase);
        }
        var invoice = send(get("/api/credit-card/" + card + "/invoice?year=2027&month=1"), null);
        assertEquals("2026-12-04", invoice.get("periodStart").asText());
        assertEquals("2027-01-03", invoice.get("closingDate").asText());
        assertEquals("2027-01-10", invoice.get("paymentDate").asText());
        assertEquals(2, invoice.get("transactions").size());
        assertEquals(new BigDecimal("30.30"), invoice.get("total").decimalValue().setScale(2));
        var next = send(get("/api/credit-card/" + card + "/invoice?year=2027&month=2"), null);
        assertEquals(1, next.get("transactions").size());
        assertEquals(500.0, next.get("total").asDouble());
        assertEquals(100.0, send(get("/api/credit-card/" + card + "/invoice?year=2026&month=12"), null).get("total").asDouble());
        var monthlyInvoices = send(get("/api/month/" + january + "/credit-card-invoices"), null);
        assertEquals(1, monthlyInvoices.size());
        assertEquals(new BigDecimal("30.30"), monthlyInvoices.get(0).get("total").decimalValue().setScale(2));
        assertEquals(2, send(get("/api/month/" + january), null).get("transactions").size());
    }

    @Test
    void creditLimit_ShouldRejectExcessAcrossMonthsAndHandleEditsPaymentDeletionAndLimitChanges() throws Exception {
        var body = cardBody();
        body.put("creditLimit", new BigDecimal("100.00"));
        body.put("usedLimit", -999);
        body.put("availableLimit", 99999);
        String card = send(post("/api/credit-card"), body).get("uuid").asText();
        var first = purchase(card);
        first.put("amount", new BigDecimal("60.00"));
        String firstUuid = send(post("/api/transaction"), first).get("uuid").asText();
        String january = findOrCreateMonth(wallet, "JANUARY", 2027).get("uuid").asText();
        var second = purchase(card);
        second.put("amount", new BigDecimal("40.00"));
        second.put("date", "2027-01-31");
        second.put("month", Map.of("uuid", january));
        String secondUuid = send(post("/api/transaction"), second).get("uuid").asText();
        var current = send(get("/api/credit-card/" + card), null);
        assertEquals(100.0, current.get("usedLimit").asDouble());
        assertEquals(0.0, current.get("availableLimit").asDouble());
        var excess = purchase(card);
        excess.put("amount", new BigDecimal("0.01"));
        mvc.perform(post("/api/transaction").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(excess))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("detail").value(org.hamcrest.Matchers.containsString("Insufficient credit card limit")));
        first.put("amount", new BigDecimal("60.01"));
        mvc.perform(put("/api/transaction/" + firstUuid).header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(first))).andExpect(status().isBadRequest());
        assertEquals(60.0, send(get("/api/transaction/" + firstUuid), null).get("amount").asDouble());
        first.put("amount", new BigDecimal("60.00"));
        send(put("/api/transaction/" + firstUuid), first);
        first.put("status", "PAID");
        send(put("/api/transaction/" + firstUuid), first);
        assertEquals(0.0, send(get("/api/credit-card/" + card), null).get("availableLimit").asDouble());
        when(calendar.today()).thenReturn(java.time.LocalDate.of(2027, 1, 25));
        send(put("/api/credit-card/" + card + "/invoice/payment?year=2027&month=1"), Map.of("status", "PAID"));
        assertEquals(60.0, send(get("/api/credit-card/" + card), null).get("availableLimit").asDouble());
        mvc.perform(put("/api/credit-card/" + card + "/limit").header("Authorization", owner).contentType("application/json")
                .content("{\"creditLimit\":39.99}")).andExpect(status().isBadRequest());
        var reduced = send(put("/api/credit-card/" + card + "/limit"), Map.of("creditLimit", 40));
        assertEquals(card, reduced.get("uuid").asText());
        assertEquals(0.0, reduced.get("availableLimit").asDouble());
        first.put("status", "UNPAID");
        mvc.perform(put("/api/transaction/" + firstUuid).header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(first))).andExpect(status().isConflict());
        assertEquals("PAID", send(get("/api/transaction/" + firstUuid), null).get("status").asText());
        mvc.perform(delete("/api/transaction/" + secondUuid).header("Authorization", owner)).andExpect(status().isNoContent());
        assertEquals(40.0, send(get("/api/credit-card/" + card), null).get("availableLimit").asDouble());
        assertEquals(200.0, send(put("/api/credit-card/" + card + "/limit"), Map.of("creditLimit", 200))
                .get("availableLimit").asDouble());
    }

    @Test
    void creditLimit_ShouldValidateConfigurationAndScopeChangesToOwner() throws Exception {
        for (String limit : List.of("0", "-1", "1.001", "10000000000000")) {
            var invalid = cardBody();
            invalid.put("creditLimit", new BigDecimal(limit));
            mvc.perform(post("/api/credit-card").header("Authorization", owner).contentType("application/json")
                    .content(json.writeValueAsString(invalid))).andExpect(status().isBadRequest());
        }
        var missing = cardBody();
        missing.remove("creditLimit");
        mvc.perform(post("/api/credit-card").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(missing))).andExpect(status().isBadRequest());
        String card = send(post("/api/credit-card"), cardBody()).get("uuid").asText();
        jdbc.update("UPDATE credit_card SET credit_limit=NULL WHERE uuid=?::uuid", card);
        assertTrue(send(get("/api/credit-card/" + card), null).get("availableLimit").isNull());
        mvc.perform(post("/api/transaction").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(purchase(card)))).andExpect(status().isBadRequest());
        mvc.perform(put("/api/credit-card/" + card + "/limit").header("Authorization", other).contentType("application/json")
                .content("{\"creditLimit\":1000}")).andExpect(status().isNotFound());
        mvc.perform(put("/api/credit-card/" + card + "/limit").contentType("application/json")
                .content("{\"creditLimit\":1000}")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/credit-card/" + card + "/limit").header("Authorization", owner).contentType("application/json")
                .content("{\"creditLimit\":0}")).andExpect(status().isBadRequest());
        send(put("/api/credit-card/" + card + "/limit"), Map.of("creditLimit", 1000));
        send(post("/api/transaction"), purchase(card));
        assertEquals(879.90, send(get("/api/credit-card/" + card), null).get("availableLimit").asDouble());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void concurrentPurchasesAndLimitChanges_ShouldNeverExceedAvailableLimit(boolean lowerLimit) throws Exception {
        var body = cardBody();
        body.put("creditLimit", 100);
        String card = send(post("/api/credit-card"), body).get("uuid").asText();
        var purchase = purchase(card);
        purchase.put("amount", 60);
        if (lowerLimit) {
            send(post("/api/transaction"), purchase);
            purchase.put("amount", 40);
        }
        String purchaseJson = json.writeValueAsString(purchase);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> buy = () -> {
                ready.countDown();
                assertTrue(start.await(10, TimeUnit.SECONDS));
                return mvc.perform(post("/api/transaction").header("Authorization", owner).contentType("application/json")
                        .content(purchaseJson)).andReturn().getResponse().getStatus();
            };
            Callable<Integer> changeLimit = () -> {
                ready.countDown();
                assertTrue(start.await(10, TimeUnit.SECONDS));
                return mvc.perform(put("/api/credit-card/" + card + "/limit").header("Authorization", owner)
                        .contentType("application/json").content("{\"creditLimit\":60}"))
                        .andReturn().getResponse().getStatus();
            };
            var first = executor.submit(buy);
            var second = executor.submit(lowerLimit ? changeLimit : buy);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(Set.of(200, 400), Set.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)));
            var result = send(get("/api/credit-card/" + card), null);
            assertTrue(result.get("usedLimit").decimalValue().compareTo(result.get("creditLimit").decimalValue()) <= 0);
            if (!lowerLimit) {
                assertEquals(60.0, result.get("usedLimit").asDouble());
                assertEquals(1, result.get("transactions").size());
            }
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }
    @Test
    void invoiceLifecycle_ShouldCloseOnceRecalculateAndSettleWithoutChangingPurchaseStatus() throws Exception {
        var body = cardBody();
        body.put("paymentDay", 10);
        String card = send(post("/api/credit-card"), body).get("uuid").asText();
        var purchase = purchase(card);
        var created = send(post("/api/transaction"), purchase);
        String purchaseUuid = created.get("uuid").asText();
        assertEquals("PAID", created.get("status").asText());
        assertEquals("OPEN", created.get("creditCardInvoiceStatus").asText());
        String invoiceUuid = created.get("creditCardInvoiceUuid").asText();
        String path = "/api/credit-card/invoice/" + invoiceUuid + "/payment";
        mvc.perform(put(path).header("Authorization", owner).contentType("application/json")
                .content("{\"status\":\"PAID\"}")).andExpect(status().isConflict());
        when(calendar.today()).thenReturn(java.time.LocalDate.of(2027, 1, 3));
        invoiceProcessor.process(UUID.fromString(wallet));
        assertEquals("OPEN", send(get("/api/credit-card/" + card + "/invoice?year=2027&month=1"), null).get("status").asText());
        when(calendar.today()).thenReturn(java.time.LocalDate.of(2027, 1, 4));
        invoiceProcessor.process(UUID.fromString(wallet));
        invoiceProcessor.process(UUID.fromString(wallet));
        var invoice = send(get("/api/credit-card/" + card + "/invoice?year=2027&month=1"), null);
        assertEquals("CLOSED", invoice.get("status").asText());
        assertEquals(0, invoice.get("paidTotal").asDouble());
        assertEquals(120.10, invoice.get("unpaidTotal").asDouble());
        String paymentUuid = invoice.get("paymentTransactionUuid").asText();
        var payment = send(get("/api/transaction/" + paymentUuid), null);
        assertTrue(payment.get("invoicePayment").asBoolean());
        assertEquals("UNPAID", payment.get("status").asText());
        assertEquals("2027-01-10", payment.get("date").asText());
        assertEquals(invoiceUuid, payment.get("creditCardInvoiceUuid").asText());
        String january = payment.get("month").get("uuid").asText();
        assertEquals(1, send(get("/api/month/" + january), null).get("transactions").size());
        purchase.put("amount", new BigDecimal("130.20"));
        send(put("/api/transaction/" + purchaseUuid), purchase);
        assertEquals(130.20, send(get("/api/transaction/" + paymentUuid), null).get("amount").asDouble());
        mvc.perform(delete("/api/transaction/" + paymentUuid).header("Authorization", owner)).andExpect(status().isConflict());
        mvc.perform(put("/api/transaction/" + paymentUuid).header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(payment))).andExpect(status().isConflict());
        mvc.perform(delete("/api/month/" + january).header("Authorization", owner)).andExpect(status().isConflict());
        mvc.perform(put(path).header("Authorization", other).contentType("application/json")
                .content("{\"status\":\"PAID\"}")).andExpect(status().isNotFound());
        mvc.perform(put(path).contentType("application/json").content("{\"status\":\"PAID\"}"))
                .andExpect(status().isUnauthorized());
        var paid = send(put(path), Map.of("status", "PAID"));
        assertEquals("PAID", paid.get("status").asText());
        assertEquals(130.20, paid.get("paidTotal").asDouble());
        assertEquals(1000.0, send(get("/api/credit-card/" + card), null).get("availableLimit").asDouble());
        assertEquals("PAID", send(get("/api/transaction/" + purchaseUuid), null).get("status").asText());
        send(put(path), Map.of("status", "PAID"));
        mvc.perform(delete("/api/transaction/" + purchaseUuid).header("Authorization", owner)).andExpect(status().isConflict());
        mvc.perform(delete("/api/month/" + december).header("Authorization", owner)).andExpect(status().isConflict());
        send(put(path), Map.of("status", "UNPAID"));
        assertEquals(869.80, send(get("/api/credit-card/" + card), null).get("availableLimit").asDouble());
        mvc.perform(delete("/api/transaction/" + purchaseUuid).header("Authorization", owner)).andExpect(status().isNoContent());
        mvc.perform(get("/api/transaction/" + paymentUuid).header("Authorization", owner)).andExpect(status().isNotFound());
        assertEquals(0, send(get("/api/month/" + january), null).get("transactions").size());
        mvc.perform(delete("/api/wallet/" + wallet).header("Authorization", owner)).andExpect(status().isNoContent());
    }

    @Test
    void concurrentClosing_ShouldGenerateOnlyOneInvoicePayment() throws Exception {
        var body = cardBody(); body.put("paymentDay", 10);
        String card = send(post("/api/credit-card"), body).get("uuid").asText();
        send(post("/api/transaction"), purchase(card));
        when(calendar.today()).thenReturn(java.time.LocalDate.of(2027, 1, 4));
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> invoiceProcessor.process(UUID.fromString(wallet)));
            var second = pool.submit(() -> invoiceProcessor.process(UUID.fromString(wallet)));
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); }
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM credit_card_invoice i JOIN credit_card c ON c.id=i.credit_card_id WHERE c.uuid=?::uuid AND i.payment_transaction_id IS NOT NULL", Integer.class, card));
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM transaction t JOIN month m ON m.id=t.month_id JOIN wallet w ON w.id=m.wallet_id WHERE w.uuid=?::uuid", Integer.class, wallet));
    }

    @Test
    void createTransactionWithInstallments_ShouldGenerateCardPurchasesAndValidateFullTotal() throws Exception {
        var body = cardBody();
        body.put("paymentDay", 10);
        String card = send(post("/api/credit-card"), body).get("uuid").asText();
        var expense = purchase(card);
        expense.put("installments", 3);
        expense.put("amount", new BigDecimal("120.00"));

        var first = send(post("/api/transaction"), expense);

        assertEquals(40, first.get("amount").asInt());
        String group = first.get("installmentGroupUuid").asText();
        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM transaction t JOIN credit_card c ON c.id=t.credit_card_id "
                + "WHERE c.uuid=?::uuid AND t.installment_group_uuid=?::uuid AND t.status='PAID' "
                + "AND t.credit_card_invoice_id IS NOT NULL", Integer.class, card, group));
        assertEquals(new BigDecimal("120.00"), jdbc.queryForObject(
                "SELECT sum(amount) FROM transaction WHERE installment_group_uuid=?::uuid", BigDecimal.class, group));
        assertEquals(3, jdbc.queryForObject("SELECT count(DISTINCT credit_card_invoice_id) FROM transaction "
                + "WHERE installment_group_uuid=?::uuid", Integer.class, group));
        assertEquals(880, send(get("/api/credit-card/" + card), null).get("availableLimit").asInt());

        expense.put("amount", 900);
        mvc.perform(post("/api/transaction").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(expense))).andExpect(status().isBadRequest());
        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM transaction WHERE credit_card_id="
                + "(SELECT id FROM credit_card WHERE uuid=?::uuid)", Integer.class, card));
    }

    @Test
    void installmentInvoicePayment_ShouldReleaseOnlySettledInstallmentAndAllowWalletDeletion() throws Exception {
        var body = cardBody(); body.put("paymentDay", 10);
        String card = send(post("/api/credit-card"), body).get("uuid").asText();
        var items = send(post("/api/credit-card/" + card + "/expenses"), Map.of("date", "2026-12-31",
                "description", "Installments", "amount", 120, "installments", 3, "responsiblePerson", "Ana", "status", "UNPAID"));
        for (var item : items) assertEquals("PAID", item.get("status").asText());
        assertEquals(120, send(get("/api/credit-card/" + card), null).get("usedLimit").asDouble());
        when(calendar.today()).thenReturn(java.time.LocalDate.of(2027, 1, 4));
        send(put("/api/credit-card/" + card + "/invoice/payment?year=2027&month=1"), Map.of("status", "PAID"));
        assertEquals(80, send(get("/api/credit-card/" + card), null).get("usedLimit").asDouble());
        String group = items.get(0).get("installmentGroupUuid").asText();
        mvc.perform(delete("/api/credit-card/" + card + "/installment-group/" + group).header("Authorization", owner))
                .andExpect(status().isConflict());
        mvc.perform(delete("/api/wallet/" + wallet).header("Authorization", owner)).andExpect(status().isNoContent());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM credit_card_invoice WHERE uuid=?::uuid", Integer.class,
                items.get(0).get("creditCardInvoiceUuid").asText()));
    }

    @Test
    void recurringCredit_ShouldRequireCardAndSynchronizePaidPurchasesUntilInvoiceSettlement() throws Exception {
        var rule = new HashMap<String, Object>(Map.of("wallet", Map.of("uuid", wallet), "description", "Streaming",
                "amount", 40, "category", "NON_NEGOTIABLE_LUXURY", "dayOfMonth", 31, "bank", "NUBANK",
                "paymentMethod", "CARD", "transactionType", "CREDIT", "responsiblePerson", "Ana"));
        mvc.perform(post("/api/recurring-transaction").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(rule))).andExpect(status().isBadRequest());
        var body = cardBody(); body.put("paymentDay", 10);
        String card = send(post("/api/credit-card"), body).get("uuid").asText();
        rule.put("creditCardUuid", card);
        String recurringUuid = send(post("/api/recurring-transaction"), rule).get("uuid").asText();
        var item = send(get("/api/month/" + december), null).get("transactions").get(0);
        assertEquals("PAID", item.get("status").asText());
        rule.put("amount", 50);
        send(put("/api/recurring-transaction/" + recurringUuid), rule);
        assertEquals(50, send(get("/api/transaction/" + item.get("uuid").asText()), null).get("amount").asDouble());
        when(calendar.today()).thenReturn(java.time.LocalDate.of(2027, 1, 4));
        send(put("/api/credit-card/" + card + "/invoice/payment?year=2027&month=1"), Map.of("status", "PAID"));
        rule.put("amount", 60);
        send(put("/api/recurring-transaction/" + recurringUuid), rule);
        assertEquals(50, send(get("/api/transaction/" + item.get("uuid").asText()), null).get("amount").asDouble());
    }

    @Test
    void cloneCredit_ShouldRequireDestinationCardAndRejectInvoicePayments() throws Exception {
        var body = cardBody(); body.put("paymentDay", 10);
        String sourceCard = send(post("/api/credit-card"), body).get("uuid").asText();
        var source = send(post("/api/transaction"), purchase(sourceCard));
        var destination = send(post("/api/wallet"), Map.of("name", "Credit clone destination"));
        String destinationWallet = destination.get("uuid").asText();
        String destinationMonth = destination.get("years").get(0).get("months").get(11).get("uuid").asText();
        body.put("wallet", Map.of("uuid", destinationWallet));
        body.put("bank", "ITAU");
        String destinationCard = send(post("/api/credit-card"), body).get("uuid").asText();
        var clone = new HashMap<String, Object>(Map.of("transactionUuids", List.of(source.get("uuid").asText()),
                "targetMonthUuid", destinationMonth));
        mvc.perform(post("/api/transaction/clone").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(clone))).andExpect(status().isBadRequest());
        clone.put("targetCreditCardUuid", sourceCard);
        mvc.perform(post("/api/transaction/clone").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(clone))).andExpect(status().isBadRequest());
        clone.put("targetCreditCardUuid", destinationCard);
        var copies = send(post("/api/transaction/clone"), clone);
        assertEquals(destinationCard, copies.get(0).get("creditCardUuid").asText());
        assertEquals("ITAU", copies.get(0).get("bank").asText());
        assertEquals("PAID", copies.get(0).get("status").asText());
        assertNotEquals(source.get("creditCardInvoiceUuid").asText(), copies.get(0).get("creditCardInvoiceUuid").asText());
        when(calendar.today()).thenReturn(java.time.LocalDate.of(2027, 1, 4));
        invoiceProcessor.process(UUID.fromString(wallet));
        var invoice = send(get("/api/credit-card/" + sourceCard + "/invoice?year=2027&month=1"), null);
        clone.put("transactionUuids", List.of(invoice.get("paymentTransactionUuid").asText()));
        mvc.perform(post("/api/transaction/clone").header("Authorization", owner).contentType("application/json")
                .content(json.writeValueAsString(clone))).andExpect(status().isBadRequest());
    }

}
