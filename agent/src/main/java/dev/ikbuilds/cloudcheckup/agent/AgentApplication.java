package dev.ikbuilds.cloudcheckup.agent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The Cloud Checkup agent: a web UI and API that answer questions about an AWS account
 * using Claude on Amazon Bedrock and the read-only tools served by the tools module.
 */
@SpringBootApplication
public class AgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(AgentApplication.class, args);
    }
}
