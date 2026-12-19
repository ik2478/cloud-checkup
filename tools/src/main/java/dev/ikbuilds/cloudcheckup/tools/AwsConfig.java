package dev.ikbuilds.cloudcheckup.tools;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.iam.IamClient;

/**
 * AWS SDK clients. Credentials come from the default provider chain:
 * EKS Pod Identity in the cluster, or your local AWS profile during development.
 */
@Configuration
class AwsConfig {

    @Bean(destroyMethod = "close")
    IamClient iamClient() {
        // IAM is a global service, so it uses the aws-global region
        return IamClient.builder()
                .region(Region.AWS_GLOBAL)
                .build();
    }
}
