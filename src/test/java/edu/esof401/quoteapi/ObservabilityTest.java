package edu.esof401.quoteapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureMetrics // metric exporters are switched off in tests by default
class ObservabilityTest {

	@Autowired
	private MockMvc mvc;

	@Test
	void prometheusExposesHttpHistogram() throws Exception {
		mvc.perform(get("/quotes/1")).andExpect(status().isOk());

		assertThat(scrape().lines()).anyMatch(line -> line.startsWith("http_server_requests_seconds_bucket")
				&& line.contains("uri=\"/quotes/{id}\"") && line.contains("application=\"quote-api\""));
	}

	@Test
	void customMetricsExposed() throws Exception {
		assertThat(scrape()).contains("quotes_served_total", "quotes_added_total", "quotes_stored");
	}

	@Test
	void unknownPathDoesNotBecomeALabel() throws Exception {
		mvc.perform(get("/wp-admin/setup.php")).andExpect(status().isNotFound());

		assertThat(scrape()).contains("status=\"404\"").doesNotContain("wp-admin");
	}

	@Test
	void onlyHealthAndPrometheusExposed() throws Exception {
		mvc.perform(get("/actuator/env")).andExpect(status().isNotFound());
	}

	private String scrape() throws Exception {
		return mvc.perform(get("/actuator/prometheus"))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
	}

}
