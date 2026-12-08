package br.project.mywallet.infrastructure.integration;

import br.project.mywallet.application.dto.FinancialAnalysisRequest;
import br.project.mywallet.infrastructure.mappers.FinancialAdviceMapper;
import br.project.mywallet.presentation.exception.FinancialAnalysisException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.http.*;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.*;
import static org.junit.jupiter.api.Assertions.*;
import static br.project.mywallet.presentation.exception.FinancialAnalysisException.Failure.*;

class HttpFinancialAdviceProviderTest {
    private final FinancialAdviceMapper mapper = Mappers.getMapper(FinancialAdviceMapper.class);
    private final FinancialAnalysisRequest request = new FinancialAnalysisRequest(1, "YEAR", 2026, null,
            "2026-12", "BRL", "pt-BR", List.of());

    private MockClientHttpResponse response(String body, HttpStatus status) {
        var response = new MockClientHttpResponse(body.getBytes(StandardCharsets.UTF_8), status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return response;
    }

    @Test
    void analyze_ShouldSendAggregateContractAndServiceCredentialAndValidateAdvice() {
        var builder = RestClient.builder().requestInterceptor((call, body, execution) -> {
            assertEquals("Bearer service-test-token", call.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
            String json = new String(body, StandardCharsets.UTF_8);
            assertTrue(json.contains("\"schemaVersion\":1"));
            assertFalse(json.contains("owner"));
            return response("{\"summary\":\"Revise seu orçamento.\",\"alerts\":[{\"severity\":\"WARNING\",\"message\":\"Saldo negativo\"}],\"recommendations\":[]}", HttpStatus.OK);
        });
        var result = new HttpFinancialAdviceProvider(builder, mapper, "https://analysis.example.test", "service-test-token").analyze(request);
        assertEquals("Revise seu orçamento.", result.summary());
        assertEquals(1, result.alerts().size());
    }

    @Test
    void analyze_WhenDisabled_ShouldReturnUnavailable() {
        var provider = new HttpFinancialAdviceProvider(RestClient.builder(), mapper, "", "");
        assertEquals(UNAVAILABLE, assertThrows(FinancialAnalysisException.class, () -> provider.analyze(request)).getFailure());
    }

    @Test
    void analyze_WhenResponseInvalid_ShouldRejectRatherThanPersistInventedAdvice() {
        for (String body : List.of("not json", "{}", "{\"summary\":\"ok\",\"alerts\":[{\"severity\":\"UNKNOWN\",\"message\":\"x\"}],\"recommendations\":[]}")) {
            var builder = RestClient.builder().requestInterceptor((call, payload, execution) -> response(body, HttpStatus.OK));
            var provider = new HttpFinancialAdviceProvider(builder, mapper, "https://analysis.example.test", "");
            assertEquals(INVALID_RESPONSE, assertThrows(FinancialAnalysisException.class, () -> provider.analyze(request)).getFailure());
        }
    }

    @Test
    void analyze_WhenServiceFailsOrTimesOut_ShouldPreserveFailureType() {
        var timeout = RestClient.builder().requestInterceptor((call, body, execution) -> {
            throw new ResourceAccessException("timeout", new SocketTimeoutException());
        });
        assertEquals(TIMEOUT, assertThrows(FinancialAnalysisException.class,
                () -> new HttpFinancialAdviceProvider(timeout, mapper, "https://analysis.example.test", "").analyze(request)).getFailure());
        var unavailable = RestClient.builder().requestInterceptor((call, body, execution) -> response("{}", HttpStatus.SERVICE_UNAVAILABLE));
        assertEquals(UNAVAILABLE, assertThrows(FinancialAnalysisException.class,
                () -> new HttpFinancialAdviceProvider(unavailable, mapper, "https://analysis.example.test", "").analyze(request)).getFailure());
    }
}
