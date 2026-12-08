package br.project.mywallet.presentation.exception;

public class FinancialAnalysisException extends RuntimeException {
    public enum Failure { UNAVAILABLE, TIMEOUT, INVALID_RESPONSE }
    private final Failure failure;

    public FinancialAnalysisException(Failure failure) {
        super(switch (failure) {
            case UNAVAILABLE -> "A análise da IA está indisponível. Tente novamente mais tarde.";
            case TIMEOUT -> "O serviço de IA demorou para responder. Tente novamente.";
            case INVALID_RESPONSE -> "O serviço de IA retornou uma resposta inválida. Tente novamente.";
        });
        this.failure = failure;
    }
    public Failure getFailure() { return failure; }
}
