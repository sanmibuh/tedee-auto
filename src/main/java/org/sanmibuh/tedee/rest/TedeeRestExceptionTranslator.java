package org.sanmibuh.tedee.rest;

import java.util.function.Function;
import lombok.experimental.UtilityClass;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@UtilityClass
public final class TedeeRestExceptionTranslator {

  public static RuntimeException translate(
      final RestClientException exception,
      final Function<RestClientException, RuntimeException> transientException,
      final Function<RestClientException, RuntimeException> permanentException) {
    return isTransient(exception)
        ? transientException.apply(exception)
        : permanentException.apply(exception);
  }

  private static boolean isTransient(final RestClientException exception) {
    if (exception instanceof RestClientResponseException response) {
      return switch (HttpStatus.resolve(response.getStatusCode().value())) {
        case METHOD_NOT_ALLOWED,
            NOT_ACCEPTABLE,
            CONFLICT,
            BAD_GATEWAY,
            SERVICE_UNAVAILABLE,
            GATEWAY_TIMEOUT ->
            true;
        case null, default -> false;
      };
    }
    return true;
  }
}
