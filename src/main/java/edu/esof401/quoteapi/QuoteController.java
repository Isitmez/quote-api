package edu.esof401.quoteapi;

import java.net.URI;

import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/quotes")
public class QuoteController {

	private static final Logger log = LoggerFactory.getLogger(QuoteController.class);

	private final QuoteStore store;

	public QuoteController(QuoteStore store) {
		this.store = store;
	}

	@GetMapping("/random")
	public Quote random(@RequestHeader(name = "X-Simulate-Failure", required = false) String simulateFailure) {
		// Fault injection for the demo: produces a real 500 for the error logs and the alert rule.
		if ("1".equals(simulateFailure)) {
			throw new IllegalStateException("simulated failure");
		}
		Quote quote = store.random();
		log.info("random quote {} served", quote.id());
		return quote;
	}

	@GetMapping("/{id}")
	public Quote byId(@PathVariable long id) {
		Quote quote = store.findById(id)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "quote " + id + " not found"));
		log.info("quote {} served", id);
		return quote;
	}

	@PostMapping
	public ResponseEntity<Quote> create(@Valid @RequestBody NewQuoteRequest request) {
		Quote quote = store.add(request.text(), request.author());
		log.info("quote {} created", quote.id());
		return ResponseEntity.created(URI.create("/quotes/" + quote.id())).body(quote);
	}

}
