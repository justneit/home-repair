package com.homerepair;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class HomeRepairApplication {

  public static void main(String[] args) {
    SpringApplication.run(HomeRepairApplication.class, args);
  }
}
