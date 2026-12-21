package edu.esof401.quoteapi;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import org.springframework.stereotype.Component;

@Component
public class QuoteStore {

	// shortcut: in-memory, lost on restart; use a database (e.g. PostgreSQL + JPA) for real persistence
	private final Map<Long, Quote> quotes = new ConcurrentHashMap<>();

	private final AtomicLong sequence = new AtomicLong();

	private final Counter served;

	private final Counter added;

	public QuoteStore(MeterRegistry registry) {
		served = registry.counter("quotes.served");
		// Not "quotes.created": Prometheus reserves the _created suffix and would rename it to quotes_total.
		added = registry.counter("quotes.added");
		registry.gaugeMapSize("quotes.stored", Tags.empty(), quotes);
		seed();
	}

	public Quote add(String text, String author) {
		Quote quote = save(text, author);
		added.increment();
		return quote;
	}

	public Optional<Quote> findById(long id) {
		Optional<Quote> quote = Optional.ofNullable(quotes.get(id));
		quote.ifPresent(q -> served.increment());
		return quote;
	}

	public Quote random() {
		// Not a random id lookup: during a concurrent add an id can exist before its quote is stored.
		int skip = ThreadLocalRandom.current().nextInt(quotes.size());
		Quote quote = quotes.values().stream().skip(skip).findFirst().orElseThrow();
		served.increment();
		return quote;
	}

	public int size() {
		return quotes.size();
	}

	private Quote save(String text, String author) {
		Quote quote = new Quote(sequence.incrementAndGet(), text, author);
		quotes.put(quote.id(), quote);
		return quote;
	}

	// Only authors who died before 1900, to avoid copyright issues.
	private void seed() {
		save("The unexamined life is not worth living.", "Socrates");
		save("The soul is dyed by the thoughts.", "Marcus Aurelius");
		save("We suffer more often in imagination than in reality.", "Seneca");
		save("Brevity is the soul of wit.", "William Shakespeare");
		save("Knowledge is power.", "Francis Bacon");
		save("The heart has its reasons, which reason does not know.", "Blaise Pascal");
		save("There is no charm equal to tenderness of heart.", "Jane Austen");
		save("The Analytical Engine weaves algebraical patterns just as the Jacquard loom weaves flowers and leaves.",
				"Ada Lovelace");
		save("Nothing great was ever achieved without enthusiasm.", "Ralph Waldo Emerson");
		save("Our life is frittered away by detail. Simplify, simplify.", "Henry David Thoreau");
	}

}
