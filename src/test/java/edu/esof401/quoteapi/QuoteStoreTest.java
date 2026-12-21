package edu.esof401.quoteapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

class QuoteStoreTest {

	private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

	private final QuoteStore store = new QuoteStore(registry);

	@Test
	void seededWithTenQuotes() {
		assertThat(store.size()).isEqualTo(10);
		assertThat(store.findById(1)).isPresent();
	}

	@Test
	void addAssignsNextIdAndIsFindable() {
		Quote added = store.add("t", "a");

		assertThat(added.id()).isEqualTo(11);
		assertThat(store.findById(11)).contains(added);
	}

	@Test
	void missingIdIsEmpty() {
		assertThat(store.findById(9999)).isEmpty();
	}

	@Test
	void randomReturnsAStoredQuote() {
		Quote quote = store.random();

		assertThat(store.findById(quote.id())).contains(quote);
	}

	@Test
	void parallelAddsGetUniqueIds() {
		var ids = IntStream.range(0, 1000).parallel()
			.mapToObj(i -> store.add("t" + i, "a").id())
			.collect(Collectors.toSet());

		assertThat(ids).hasSize(1000);
		assertThat(store.size()).isEqualTo(1010);
	}

	@Test
	void countersCount() {
		store.random();
		store.add("t", "a");

		assertThat(registry.get("quotes.served").counter().count()).isEqualTo(1.0);
		assertThat(registry.get("quotes.created").counter().count()).isEqualTo(1.0);
		assertThat(registry.get("quotes.stored").gauge().value()).isEqualTo(11.0);
	}

}
