package com.zuhlke.tradenet.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class ChatMvpApplication {

	public static void main(String[] args) {
		SpringApplication.run(ChatMvpApplication.class, args);
	}

	// Boot's Jackson auto-configuration didn't register a default ObjectMapper bean in
	// this setup (spring-boot-starter-webmvc alone, no starter-json) - declaring it
	// explicitly is simpler and more predictable than chasing which starter provides
	// it. Used both by Spring MVC's JSON responses and by the hand-rolled WebSocket
	// envelope (de)serialization in the ws package.
	@Bean
	public ObjectMapper objectMapper() {
		return new ObjectMapper().findAndRegisterModules();
	}

}
