package br.project.mywallet.infrastructure.integration;

import br.project.mywallet.application.dto.FinancialAdviceDTO;
import br.project.mywallet.application.dto.FinancialAnalysisRequest;
import br.project.mywallet.application.financialanalysis.FinancialAdviceProvider;
import br.project.mywallet.domain.model.FinancialAdvice;
import br.project.mywallet.infrastructure.mappers.FinancialAdviceMapper;
import br.project.mywallet.presentation.exception.FinancialAnalysisException;
import static br.project.mywallet.presentation.exception.FinancialAnalysisException.Failure.*;
import java.net.SocketTimeoutException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;

@Component
public class HttpFinancialAdviceProvider implements FinancialAdviceProvider {
    private final RestClient client;
    private final String url;
    private final String token;
    private final FinancialAdviceMapper mapper;

    public HttpFinancialAdviceProvider(RestClient.Builder builder, FinancialAdviceMapper mapper,
            @Value("${mywallet.ai.url:}") String url, @Value("${mywallet.ai.token:}") String token) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(30000);
        this.client = builder.requestFactory(factory).build();
        this.mapper = mapper;
        this.url = url;
        this.token = token;
    }

    @Override
    public FinancialAdvice analyze(FinancialAnalysisRequest request) {
        if (url.isBlank()) throw new FinancialAnalysisException(UNAVAILABLE);
        try {
            var call = client.post().uri(url).contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON);
            if (!token.isBlank()) call.headers(headers -> headers.setBearerAuth(token));
            FinancialAdviceDTO body = call.body(request).retrieve().body(FinancialAdviceDTO.class);
            if (body == null) throw new FinancialAnalysisException(INVALID_RESPONSE);
            FinancialAdvice advice = mapper.toDomain(body);
            advice.validate();
            return advice;
        } catch (ResourceAccessException ex) {
            for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
                if (cause instanceof SocketTimeoutException || cause instanceof java.net.http.HttpTimeoutException) {
                    throw new FinancialAnalysisException(TIMEOUT);
                }
            }
            throw new FinancialAnalysisException(UNAVAILABLE);
        } catch (RestClientResponseException ex) {
            throw new FinancialAnalysisException(ex.getStatusCode().is5xxServerError() || ex.getStatusCode().value() == 429
                    ? UNAVAILABLE : INVALID_RESPONSE);
        } catch (RestClientException | IllegalArgumentException ex) {
            throw new FinancialAnalysisException(INVALID_RESPONSE);
        }
    }
}
