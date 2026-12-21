package edu.esof401.quoteapi;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

@SpringBootApplication
public class QuoteApiApplication {

	private static final Logger log = LoggerFactory.getLogger(QuoteApiApplication.class);

	public static void main(String[] args) {
		SpringApplication.run(QuoteApiApplication.class, args);
	}

	@EventListener(ApplicationReadyEvent.class)
	void logStartup() {
		log.info("service started by Eren İşitmez (20222022407)");
	}

}
