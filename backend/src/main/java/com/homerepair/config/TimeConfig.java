package com.homerepair.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TimeConfig {

  /** All authentication timestamps are UTC. */
  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }
}
