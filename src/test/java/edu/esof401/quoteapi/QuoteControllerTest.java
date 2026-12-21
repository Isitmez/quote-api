package edu.esof401.quoteapi;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class QuoteControllerTest {

	@Autowired
	private MockMvc mvc;

	@Test
	void randomReturnsQuote() throws Exception {
		mvc.perform(get("/quotes/random"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").exists())
			.andExpect(jsonPath("$.text").exists())
			.andExpect(jsonPath("$.author").exists());
	}

	@Test
	void getByIdReturnsQuote() throws Exception {
		mvc.perform(get("/quotes/1")).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(1));
	}

	@Test
	void missingIdIs404ProblemDetail() throws Exception {
		mvc.perform(get("/quotes/9999"))
			.andExpect(status().isNotFound())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.status").value(404));
	}

	@Test
	void nonNumericIdIs400() throws Exception {
		mvc.perform(get("/quotes/abc"))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
	}

	@Test
	void overflowIdIs400() throws Exception {
		mvc.perform(get("/quotes/99999999999999999999"))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
	}

	@Test
	void createReturns201AndLocation() throws Exception {
		String location = mvc
			.perform(post("/quotes").contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"Know thyself\",\"author\":\"Socrates\"}"))
			.andExpect(status().isCreated())
			.andExpect(header().string("Location", matchesPattern("/quotes/\\d+")))
			.andExpect(jsonPath("$.text").value("Know thyself"))
			.andReturn()
			.getResponse()
			.getHeader("Location");

		mvc.perform(get(location)).andExpect(status().isOk()).andExpect(jsonPath("$.text").value("Know thyself"));
	}

	@ParameterizedTest
	@MethodSource
	void invalidBodiesAre400(String body) throws Exception {
		mvc.perform(post("/quotes").contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
	}

	static Stream<String> invalidBodiesAre400() {
		return Stream.of("{}", "{\"text\":\"\",\"author\":\"x\"}", "{\"text\":\"x\"}",
				"{\"text\":\"" + "x".repeat(501) + "\",\"author\":\"x\"}",
				"{\"text\":\"x\",\"author\":\"" + "x".repeat(101) + "\"}", "not json");
	}

	@Test
	void wrongContentTypeIs415() throws Exception {
		mvc.perform(post("/quotes").contentType(MediaType.TEXT_PLAIN).content("hello"))
			.andExpect(status().isUnsupportedMediaType())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
	}

	@Test
	void simulatedFailureIs500WithoutStackTrace() throws Exception {
		mvc.perform(get("/quotes/random").header("X-Simulate-Failure", "1"))
			.andExpect(status().isInternalServerError())
			.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value("internal error"))
			.andExpect(content().string(not(containsString("at edu.esof401"))))
			.andExpect(content().string(not(containsString("Exception"))));
	}

	@Test
	void healthIsUp() throws Exception {
		mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
	}

}
