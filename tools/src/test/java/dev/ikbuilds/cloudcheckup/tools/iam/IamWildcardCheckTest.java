package dev.ikbuilds.cloudcheckup.tools.iam;

import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.iam.IamClient;
import software.amazon.awssdk.services.iam.model.GetPolicyVersionRequest;
import software.amazon.awssdk.services.iam.model.GetPolicyVersionResponse;
import software.amazon.awssdk.services.iam.model.ListPoliciesRequest;
import software.amazon.awssdk.services.iam.model.ListPoliciesResponse;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class IamWildcardCheckTest {

    private static final String ARN = "arn:aws:iam::123456789012:policy/LambdaAllAccess";

    @Test
    void reportNeverContainsTheAccountId() {
        var report = new IamWildcardCheck(new FakeIam()).findWildcardIamPolicies();

        assertThat(report.policiesScanned()).isEqualTo(1);
        assertThat(report.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.policyName()).isEqualTo("LambdaAllAccess");
            assertThat(finding.arn()).isEqualTo("arn:aws:iam::************:policy/LambdaAllAccess");
        });
        assertThat(report.toString()).doesNotContain("123456789012");
    }

    /** Returns one policy that allows every Lambda action. */
    private static class FakeIam implements IamClient {

        @Override
        public ListPoliciesResponse listPolicies(ListPoliciesRequest request) {
            return ListPoliciesResponse.builder()
                    .policies(p -> p.policyName("LambdaAllAccess").arn(ARN)
                            .defaultVersionId("v1").attachmentCount(0))
                    .isTruncated(false)
                    .build();
        }

        @Override
        public GetPolicyVersionResponse getPolicyVersion(GetPolicyVersionRequest request) {
            // AWS still needs the real ARN, so only the report is masked
            assertThat(request.policyArn()).isEqualTo(ARN);
            String json = """
                    {"Statement": {"Effect": "Allow", "Action": "lambda:*", "Resource": "*"}}
                    """;
            return GetPolicyVersionResponse.builder()
                    .policyVersion(v -> v.document(URLEncoder.encode(json, StandardCharsets.UTF_8)))
                    .build();
        }

        @Override
        public String serviceName() {
            return "iam";
        }

        @Override
        public void close() {
        }
    }
}
