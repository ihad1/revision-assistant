package com.revision;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class RevisionApplication {

    public static void main(String[] args) {
        SpringApplication.run(RevisionApplication.class, args);
    }

}
