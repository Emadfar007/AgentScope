package dev.agentscope.app;

import com.openai.errors.OpenAIIoException;
import com.openai.errors.OpenAIInvalidDataException;
import com.openai.errors.OpenAIServiceException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Fixed public diagnostics. Raw provider messages, bodies and causes are deliberately discarded. */
public final class LiveAgentException extends IllegalStateException {
    public enum Code {
        CONFIGURATION_MISSING, CONFIGURATION_INVALID, AUTHENTICATION_REJECTED, BILLING_LIMIT,
        ACCESS_DENIED, MODEL_OR_ENDPOINT_NOT_FOUND, RATE_OR_QUOTA_LIMIT, REQUEST_REJECTED,
        PROVIDER_UNAVAILABLE, PROVIDER_TIMEOUT, TRANSPORT_FAILED, INVALID_PROVIDER_RESPONSE,
        PROVIDER_FAILURE, EMPTY_RESPONSE, TRUNCATED_RESPONSE, REFUSED_RESPONSE, CONTRACT_INVALID
    }
    private final Code code;
    public LiveAgentException(Code code) { super(message(code));this.code=code; }
    public String code() { return code.name(); }

    static LiveAgentException providerFailure(RuntimeException failure) {
        Set<Throwable> seen=Collections.newSetFromMap(new IdentityHashMap<>());
        boolean transport=false;
        for(Throwable current=failure;current!=null&&seen.add(current);current=current.getCause()) {
            if(current instanceof OpenAIServiceException service) {
                int status=service.statusCode();
                Code code=switch(status) {
                    case 401 -> Code.AUTHENTICATION_REJECTED;
                    case 402 -> Code.BILLING_LIMIT;
                    case 403 -> Code.ACCESS_DENIED;
                    case 404 -> Code.MODEL_OR_ENDPOINT_NOT_FOUND;
                    case 408,504 -> Code.PROVIDER_TIMEOUT;
                    case 429 -> Code.RATE_OR_QUOTA_LIMIT;
                    default -> status>=500?Code.PROVIDER_UNAVAILABLE:Code.REQUEST_REJECTED;
                };
                return new LiveAgentException(code);
            }
            if(current instanceof SocketTimeoutException||current instanceof HttpTimeoutException) return new LiveAgentException(Code.PROVIDER_TIMEOUT);
            if(current instanceof OpenAIInvalidDataException) return new LiveAgentException(Code.INVALID_PROVIDER_RESPONSE);
            if(current instanceof OpenAIIoException) transport=true;
        }
        return new LiveAgentException(transport?Code.TRANSPORT_FAILED:Code.PROVIDER_FAILURE);
    }
    private static String message(Code code) {
        return switch(code) {
            case CONFIGURATION_MISSING -> "Set OPENROUTER_API_KEY and OPENROUTER_MODEL before using live mode.";
            case CONFIGURATION_INVALID -> "The live model configuration is invalid. Check the OpenRouter endpoint and model settings.";
            case AUTHENTICATION_REJECTED -> "OpenRouter rejected the API credentials. Check OPENROUTER_API_KEY and restart the local app.";
            case BILLING_LIMIT -> "OpenRouter rejected the request because of a billing or credit limit. Check the account balance and spending limits.";
            case ACCESS_DENIED -> "OpenRouter denied access to this model. Check the key permissions and account restrictions.";
            case MODEL_OR_ENDPOINT_NOT_FOUND -> "The configured model or API endpoint was not found. Check OPENROUTER_MODEL and OPENROUTER_BASE_URL.";
            case RATE_OR_QUOTA_LIMIT -> "OpenRouter reported a rate or quota limit. Check account limits and try a new run later.";
            case REQUEST_REJECTED -> "The provider rejected the model request. Check model support and request settings.";
            case PROVIDER_UNAVAILABLE -> "The model provider is temporarily unavailable. Try a new run later.";
            case PROVIDER_TIMEOUT -> "The model provider timed out. No completed answer was assumed; try a new run later.";
            case TRANSPORT_FAILED -> "The app could not reach the model provider. Check the local network and OpenRouter endpoint.";
            case INVALID_PROVIDER_RESPONSE -> "The provider returned an unreadable response. No completed answer was assumed.";
            case PROVIDER_FAILURE -> "The model request failed. Check the provider configuration and try a new run later.";
            case EMPTY_RESPONSE -> "The model returned no final answer. The task was not marked complete.";
            case TRUNCATED_RESPONSE -> "The model stopped at its output limit before completing the answer. Try a shorter task or adjust the model output limit.";
            case REFUSED_RESPONSE -> "The model provider refused or filtered the answer. No completed answer was assumed.";
            case CONTRACT_INVALID -> "The model could not return a valid contract after one correction attempt. No tools have run.";
        };
    }
}
