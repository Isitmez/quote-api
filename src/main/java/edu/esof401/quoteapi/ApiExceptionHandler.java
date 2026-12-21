package edu.esof401.quoteapi;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns every exception into an RFC 9457 Problem Detail and logs it: 4xx at WARN, 5xx at ERROR. */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	// Every exception Spring MVC knows (validation, bad JSON, wrong type, 404, 415, ...) passes through here.
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		HttpServletRequest http = ((ServletWebRequest) request).getRequest();
		log.atLevel(status.is5xxServerError() ? Level.ERROR : Level.WARN)
			.log("{} {} -> {} {}", http.getMethod(), http.getRequestURI(), status.value(),
					ex.getClass().getSimpleName());
		return super.handleExceptionInternal(ex, body, headers, status, request);
	}

	// The cause goes to the log only; the client gets a generic message.
	@ExceptionHandler(Exception.class)
	public ProblemDetail handleUnexpected(Exception ex, HttpServletRequest request) {
		log.error("{} {} -> 500 {}", request.getMethod(), request.getRequestURI(), ex.getClass().getSimpleName(), ex);
		return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "internal error");
	}

}
